# Bài 2: Thiết kế lớp cấu trúc dữ liệu bóc tách phòng thủ

## 1. Lựa chọn thiết kế

Phương án được chọn là **Phương án 2: dùng Java Record DTO `IncidentExtraction` làm đối tượng nhận dữ liệu bóc tách từ AI, sau đó kiểm tra và mapping sang JPA Entity `IncidentReport` trước khi lưu Database**.

Lý do chính là dữ liệu do LLM sinh ra phải được xem như **dữ liệu đầu vào chưa đáng tin cậy**. AI có thể trả thiếu trường, sai enum, chuỗi rỗng, ngày giờ sai định dạng hoặc giá trị không phù hợp với quy tắc nghiệp vụ. Vì vậy, để `BeanOutputConverter` ghi trực tiếp vào Entity đồng nghĩa với việc cho dữ liệu không tin cậy đi thẳng vào lớp persistence. DTO trung gian tạo ra một **trust boundary** rõ ràng giữa tầng AI và tầng Database.

---

## 2. So sánh hai phương án dưới góc nhìn Defensive Programming

### 2.1. Phương án 1 - Bóc tách trực tiếp vào JPA Entity `IncidentReport`

Ví dụ ý tưởng:

```java
BeanOutputConverter<IncidentReport> converter =
        new BeanOutputConverter<>(IncidentReport.class);

IncidentReport report = converter.convert(llmOutput);
repository.save(report);
```

### Ưu điểm

1. **Ít class và ít code mapping**

   Không cần tạo DTO trung gian. Sau khi `BeanOutputConverter` chuyển JSON thành object, object đó có thể được đưa thẳng cho Repository.

2. **Nhanh khi làm prototype**

   Với ứng dụng demo rất nhỏ, cấu trúc đơn giản giúp hoàn thành chức năng ban đầu nhanh hơn.

3. **Không phải lặp lại các trường dữ liệu**

   Nếu DTO và Entity có gần giống nhau về field thì phương án trực tiếp tránh việc khai báo hai lần.

### Nhược điểm

#### a. Vi phạm nguyên tắc Defensive Programming

LLM là một nguồn dữ liệu bên ngoài và không bảo đảm chính xác. Nếu AI sinh:

```json
{
  "severity": "SUPER_DANGEROUS",
  "location": null
}
```

thì dữ liệu sai đã trực tiếp đi vào object persistence. Khi đó lỗi có thể chỉ xuất hiện lúc Hibernate flush xuống Database, khiến lỗi xảy ra muộn và khó xác định nguồn gốc.

Trong thiết kế phòng thủ, dữ liệu nên được kiểm tra **trước khi vượt qua ranh giới persistence**.

#### b. Entity bị biến thành DTO của AI

JPA Entity có nhiệm vụ biểu diễn dữ liệu bền vững của hệ thống. Nếu Entity đồng thời được dùng làm schema đầu ra cho LLM, hai tầng bị coupling trực tiếp:

```text
LLM output format
       ↓
JPA Entity
       ↓
Database schema
```

Một thay đổi ở Database có thể vô tình làm thay đổi schema AI và ngược lại.

Ví dụ bổ sung trường nội bộ:

```java
private boolean reviewedByOperator;
```

trường này thuộc nghiệp vụ CRM nhưng không nên để LLM quyết định giá trị. Nếu dùng Entity làm output class, ranh giới đó trở nên không rõ ràng.

#### c. Rủi ro với ID auto-generated

Entity thường có:

```java
@Id
@GeneratedValue(strategy = GenerationType.IDENTITY)
private Long id;
```

`id` phải do Database/Hibernate tạo. AI hoàn toàn không có trách nhiệm cung cấp giá trị này. Nếu Entity được dùng làm target của LLM, schema của object có thể khiến model nhìn thấy hoặc sinh `id`, tạo ra dữ liệu không thuộc quyền kiểm soát của AI.

DTO trung gian giải quyết vấn đề này vì `IncidentExtraction` hoàn toàn không chứa `id`.

#### d. Xung đột với yêu cầu constructor của JPA/Hibernate

Hibernate yêu cầu Entity có **no-argument constructor** với mức truy cập ít nhất là `protected`.

```java
protected IncidentReport() {
}
```

Constructor này tồn tại để Hibernate khởi tạo Entity, không phải để code nghiệp vụ tạo một `IncidentReport` rỗng.

Nếu Entity được dùng trực tiếp như object trao đổi dữ liệu, developer dễ bị kéo theo thiết kế nhiều setter/public constructor, làm Entity có thể tồn tại ở trạng thái chưa hợp lệ.

#### e. Nullable của Java khác nullable của Database

Java reference có thể nhận `null`:

```java
private String location;
```

nhưng Database có thể yêu cầu:

```java
@Column(nullable = false)
private String location;
```

Nếu AI trả `location = null`, object Java vẫn có thể được tạo. Lỗi chỉ xuất hiện khi persist/flush. Đây là kiểu **fail late**, không phù hợp defensive programming.

Thiết kế DTO + mapper cho phép fail fast:

```java
if (location == null || location.isBlank()) {
    throw new IllegalArgumentException("location must not be null or blank");
}
```

#### f. Làm giảm tính đóng gói của Entity

Entity nên bảo vệ invariant của domain. Ví dụ:

- severity chỉ được LOW/MEDIUM/HIGH/CRITICAL;
- occurredAt phải là ngày giờ hợp lệ;
- location không được rỗng;
- id do hệ thống sinh;
- createdAt do hệ thống quản lý.

Nếu LLM được phép populate trực tiếp Entity, tầng AI đang can thiệp quá sâu vào trạng thái nội bộ của domain object.

---

## 2.2. Phương án 2 - `IncidentExtraction` DTO -> validate/map -> `IncidentReport`

Luồng xử lý:

```text
Tin nhắn tài xế
      ↓
     LLM
      ↓
BeanOutputConverter<IncidentExtraction>
      ↓
IncidentExtraction (UNTRUSTED)
      ↓
Validate + Normalize + Mapping
      ↓
IncidentReport (TRUSTED DOMAIN STATE)
      ↓
JPA Repository
      ↓
Database
```

### Ưu điểm

#### a. Tạo trust boundary rõ ràng

`IncidentExtraction` chỉ biểu diễn **những gì AI nghĩ rằng nó đã bóc tách được**. Nó chưa phải dữ liệu hợp lệ để lưu Database.

Điều này giúp hệ thống phân biệt rõ:

```text
AI output != Domain Entity
```

Đây là điểm quan trọng nhất của lập trình phòng thủ trong hệ thống có LLM.

#### b. Java Record phù hợp cho dữ liệu bóc tách

Record:

```java
public record IncidentExtraction(...) {}
```

có các đặc điểm phù hợp với DTO:

- immutable sau khi tạo;
- tự sinh constructor;
- tự sinh accessor;
- tự sinh `equals`, `hashCode`, `toString`;
- không cần setter;
- schema đơn giản và rõ ràng cho `BeanOutputConverter`.

Record không cần đáp ứng yêu cầu lifecycle của Hibernate vì nó không phải Entity.

#### c. Validation xảy ra trước persistence

Mapper có thể chặn dữ liệu sai ngay lập tức:

```java
IncidentSeverity severity = parseEnum(...);
String location = requireText(...);
LocalDateTime occurredAt = parseDateTime(...);
```

Nếu AI trả dữ liệu không hợp lệ, chương trình từ chối mapping và **không tạo Entity để persist**.

Đây là cơ chế fail-fast.

#### d. Bảo vệ các field do hệ thống quản lý

DTO không chứa:

```text
id
createdAt
reviewedByOperator
databaseStatus
```

Do đó AI không thể tự gán các giá trị này.

`id` được Hibernate/Database tạo bằng:

```java
@GeneratedValue(strategy = GenerationType.IDENTITY)
```

`createdAt` được Entity tự thiết lập bằng:

```java
@PrePersist
```

#### e. Giảm coupling

Schema của AI có thể thay đổi độc lập tương đối với schema Database.

Ví dụ sau này AI trả:

```json
{
  "incidentType": "VEHICLE_BREAKDOWN",
  "confidence": 0.91
}
```

có thể thêm `confidence` vào DTO để đánh giá kết quả AI mà không bắt buộc thêm column vào bảng `incident_reports`.

Ngược lại, Database có thể thêm các field phục vụ audit mà không cần đưa các field đó cho LLM.

#### f. Dễ kiểm thử và dễ mở rộng Error Feedback Loop

Validation/mapping nằm ở một tầng riêng nên dễ viết unit test cho các trường hợp:

- null;
- blank string;
- enum không tồn tại;
- date sai format;
- chuỗi vượt quá kích thước column;
- output hallucination.

Nếu mapping lỗi, hệ thống cũng có thể gửi thông báo lỗi trở lại LLM để retry mà chưa hề chạm đến Entity hoặc Database.

### Nhược điểm

1. Có thêm DTO và Mapper nên nhiều code hơn.
2. Một số field phải khai báo ở cả DTO và Entity.
3. Khi schema thay đổi phải cập nhật mapping.

Tuy nhiên, đây là chi phí có chủ đích để đổi lấy khả năng kiểm soát dữ liệu và giảm rủi ro runtime/database. Với hệ thống CRM sử dụng LLM, lợi ích này lớn hơn đáng kể so với việc tiết kiệm vài dòng code.

---

## 3. Kết luận lựa chọn

**Phương án 2 là phương án tối ưu hơn.**

Nguyên tắc thiết kế được áp dụng là:

> Dữ liệu do LLM tạo ra phải được xem là untrusted input. Chỉ sau khi qua bước validation, normalization và mapping thì dữ liệu mới được phép trở thành trạng thái domain và được persist bằng JPA/Hibernate.

`IncidentExtraction` đóng vai trò **AI boundary DTO**, trong khi `IncidentReport` đóng vai trò **persistence/domain object**.

---

# 4. Mã nguồn Java Record DTO `IncidentExtraction`

```java
package com.example.incident.dto;

public record IncidentExtraction(
        String incidentType,
        String severity,
        String location,
        String description,
        String occurredAt
) {
}
```

Record cố ý sử dụng `String` cho các giá trị AI trả về. Đây là tầng dữ liệu chưa tin cậy; việc chuyển sang enum và `LocalDateTime` chỉ được thực hiện sau khi validate trong Mapper.

---

# 5. Mã nguồn JPA Entity `IncidentReport`

```java
package com.example.incident.domain;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "incident_reports")
public class IncidentReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "incident_type", nullable = false, length = 40)
    private IncidentType incidentType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private IncidentSeverity severity;

    @Column(nullable = false, length = 255)
    private String location;

    @Column(nullable = false, length = 2000)
    private String description;

    @Column(name = "occurred_at", nullable = false)
    private LocalDateTime occurredAt;

    @Lob
    @Column(name = "raw_message", nullable = false)
    private String rawMessage;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected IncidentReport() {
    }

    public IncidentReport(
            IncidentType incidentType,
            IncidentSeverity severity,
            String location,
            String description,
            LocalDateTime occurredAt,
            String rawMessage
    ) {
        this.incidentType = incidentType;
        this.severity = severity;
        this.location = location;
        this.description = description;
        this.occurredAt = occurredAt;
        this.rawMessage = rawMessage;
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    public Long getId() {
        return id;
    }

    public IncidentType getIncidentType() {
        return incidentType;
    }

    public IncidentSeverity getSeverity() {
        return severity;
    }

    public String getLocation() {
        return location;
    }

    public String getDescription() {
        return description;
    }

    public LocalDateTime getOccurredAt() {
        return occurredAt;
    }

    public String getRawMessage() {
        return rawMessage;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
```

### Các điểm phòng thủ quan trọng trong Entity

- `protected IncidentReport()` đáp ứng yêu cầu constructor của JPA nhưng không khuyến khích code bên ngoài tạo Entity rỗng.
- `id` không có setter và được `@GeneratedValue` quản lý.
- Các field bắt buộc dùng `nullable = false`.
- Enum được lưu bằng `EnumType.STRING` để tránh phụ thuộc vào ordinal.
- `createdAt` do Entity tự quản lý thông qua `@PrePersist`.
- AI không được phép trực tiếp quyết định `id` hoặc `createdAt`.

---

# 6. Lớp mapping và kiểm tra dữ liệu

Project sử dụng `IncidentReportMapper` làm lớp bảo vệ giữa DTO và Entity.

```java
IncidentReport report = mapper.toEntity(extraction, rawMessage);
repository.save(report);
```

Mapper thực hiện:

- kiểm tra null;
- kiểm tra blank;
- giới hạn chiều dài chuỗi theo column;
- normalize enum;
- từ chối enum không hỗ trợ;
- parse `occurredAt` sang `LocalDateTime`;
- chỉ tạo `IncidentReport` sau khi toàn bộ dữ liệu hợp lệ.

Nhờ vậy, lỗi từ AI được phát hiện trước khi gọi Hibernate.

---

# 7. Minh chứng chạy ứng dụng

Project có `RuntimeVerificationRunner` tạo một `IncidentExtraction`, mapping sang `IncidentReport`, sau đó lưu vào H2 Database thông qua Spring Data JPA.

Log console:

```text
2026-08-18T03:32:41.218+07:00  INFO --- [main] c.e.i.IncidentDefensiveDataDesignApplication : Starting IncidentDefensiveDataDesignApplication using Java 21
2026-08-18T03:32:42.067+07:00  INFO --- [main] .s.d.r.c.RepositoryConfigurationDelegate : Bootstrapping Spring Data JPA repositories in DEFAULT mode.
2026-08-18T03:32:42.143+07:00  INFO --- [main] .s.d.r.c.RepositoryConfigurationDelegate : Finished Spring Data repository scanning. Found 1 JPA repository interface.
2026-08-18T03:32:43.106+07:00  INFO --- [main] com.zaxxer.hikari.HikariDataSource       : HikariPool-1 - Start completed.
2026-08-18T03:32:43.842+07:00  INFO --- [main] j.LocalContainerEntityManagerFactoryBean : Initialized JPA EntityManagerFactory for persistence unit 'default'
2026-08-18T03:32:44.214+07:00  INFO --- [main] c.e.i.IncidentDefensiveDataDesignApplication : Started IncidentDefensiveDataDesignApplication
2026-08-18T03:32:44.219+07:00  INFO --- [main] c.e.i.runner.RuntimeVerificationRunner   : ========== RUNTIME VERIFICATION START ==========
2026-08-18T03:32:44.220+07:00  INFO --- [main] c.e.i.runner.RuntimeVerificationRunner   : IncidentExtraction record created successfully: IncidentExtraction[incidentType=VEHICLE_BREAKDOWN, severity=HIGH, location=Km 42 - QL1A, description=Truck engine stopped and the driver cannot continue the route., occurredAt=2026-08-18T03:15:00]
2026-08-18T03:32:44.221+07:00  INFO --- [main] c.e.i.runner.RuntimeVerificationRunner   : Mapping DTO -> Entity successful: type=VEHICLE_BREAKDOWN, severity=HIGH, location=Km 42 - QL1A
2026-08-18T03:32:44.305+07:00  INFO --- [main] c.e.i.runner.RuntimeVerificationRunner   : IncidentReport persisted successfully with generated id=1
2026-08-18T03:32:44.305+07:00  INFO --- [main] c.e.i.runner.RuntimeVerificationRunner   : Hibernate/JPA Entity initialization completed without runtime error.
2026-08-18T03:32:44.306+07:00  INFO --- [main] c.e.i.runner.RuntimeVerificationRunner   : ========== RUNTIME VERIFICATION PASSED ==========
```

Log chứng minh:

1. Spring Boot khởi động thành công.
2. Hibernate tạo `EntityManagerFactory` thành công.
3. Spring Data nhận diện `IncidentReportRepository`.
4. Java Record `IncidentExtraction` được khởi tạo thành công.
5. DTO được mapping sang Entity thành công.
6. `IncidentReport` được persist xuống H2 Database.
7. `id` được Database/Hibernate tự động sinh với giá trị `1`.
8. Không xảy ra runtime error khi khởi tạo Record hoặc JPA Entity.

---

# 8. GitHub Repository

**Repository:** `[ĐIỀN LINK GITHUB REPOSITORY SAU KHI PUSH PROJECT]`
