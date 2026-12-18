# PHIẾU NỘP BÀI – HACKATHON 01

- **Mã đề:** 02
- **Họ và tên:** Phạm Việt An
- **Lớp:** HN-KS24-CNTT2
- **Link repository GitHub:** [HN-KS24-CNTT2_AIDD_Hackathon01_De02](https://github.com/PhamVietAn/HN-KS24-CNTT2_AIDD_Hackathon01_De02)
- **Hệ điều hành:** Windows
- **Phiên bản Java, Node.js:** Eclipse Temurin 17.0.21.1, Node.js 24.22.1

---

## 1. Tài liệu chuẩn bị trước khi giao việc cho agent (mục 4.5)

- Quy ước dự án trong [AGENTS.md](lenshub-rental/AGENTS.md).
- Đặc tả, trường hợp biên và phạm vi trong [SPEC.md](lenshub-rental/SPEC.md). Quyết định về trả sớm nằm ở mục [Quyết định trả máy sớm](lenshub-rental/SPEC.md#quyết-định-trả-máy-sớm).
- Các bước và cách kiểm trong [PLAN.md](lenshub-rental/PLAN.md).

Agent GPT‑6.1 Sol đọc đề và khảo sát starter kit trước. Ba tệp chuẩn bị được commit trước khi giao lần lượt ba nhóm triển khai 4.1–4.3. Phiên làm việc dùng Codex.

---

## 2. Bằng chứng chạy thật – mục 4.1 (Lọc theo ngày, theo loại, nhận máy)

Các bảng dưới đây ghi yêu cầu HTTP và phần chính của phản hồi từ backend chạy với MySQL 8. Phép thử dùng `http://localhost:18080/api` và dữ liệu từ `init.sql` trong schema riêng. Ứng dụng chạy mặc định ở `http://localhost:8080/api`.

| Yêu cầu gửi đi | HTTP | Kết quả nhận được |
| --- | --- | --- |
| `GET /health` | 200 | `today=2026-12-21`, `ok=true`. |
| `GET /rentals?date=2026-12-22` | 200 | ID `1, 3, 6, 7`, gồm #3 và #6 kết thúc đúng ngày lọc. |
| `GET /rentals?date=2026-12-22&category=LENS&status=PICKED_UP` | 200 | ID `6, 7`. |
| `GET /rentals?date=2026-13-01` | 400 | `date is not a valid calendar date`. |
| `GET /rentals?category=OTHER` | 400 | `Invalid category filter`. |
| `POST /rentals/1/pickup` | 200 | Đơn #1 chuyển sang `PICKED_UP`. |
| Gửi lại `POST /rentals/1/pickup` | 409 | `Only RESERVED rentals can be picked up`. |
| `POST /rentals/2/pickup` | 409 | `Pick-up is only allowed during the rental period`. |
| `POST /rentals/99999/pickup` | 404 | `Rental not found`. |

---

## 3. Bằng chứng chạy thật – mục 4.2 (Gia hạn và lịch sử)

Các dòng `Gia hạn` gửi `POST /rentals/{id}/extend` với JSON `{"newEndDate":"YYYY-MM-DD"}`. Các lần gia hạn của mỗi đơn được chạy theo thứ tự trong bảng.

| Yêu cầu gửi đi | HTTP | Kết quả nhận được |
| --- | --- | --- |
| Gia hạn #4 đến `2026-12-28` | 409 | `Device is booked during the extra days`. Đơn #5 bắt đầu đúng ngày 28. |
| Gia hạn #9 đến `2026-12-30` | 409 | `Maximum extension limit (2) reached`. |
| Gia hạn #6 đến `2026-12-24` | 200 | Thêm 2 ngày, phí 240.000 đ, lịch sử có 1 bản ghi. Đơn `CANCELLED` #12 không giữ lịch. |
| Gia hạn #4 đến `2026-12-27` | 200 | Thêm 2 ngày, phí 300.000 đ. |
| Gia hạn #1 đến `2026-12-28` | 200 | Thêm 5 ngày, phí 1.380.000 đ. |
| Gia hạn #10 đến `2026-12-20` | 409 | `Overdue rentals cannot be extended`. |
| Gia hạn #12 đến `2026-12-25` | 409 | `Only active rentals can be extended`. |
| Gia hạn #99999 đến `2026-12-25` | 404 | `Rental not found`. |
| Gia hạn #5 đến `2026-13-01` | 400 | `newEndDate is not a valid calendar date`. |
| Gia hạn #5 đến `2026-12-30` hoặc `2027-01-07` | 400 | `One extension must add 1 to 7 days`. Hai lần thử thêm lần lượt 0 và 8 ngày. |
| Gia hạn #6 đến `2026-12-25` | 200 | Thêm 1 ngày, phí lần này 120.000 đ. Tổng phí gia hạn 360.000 đ. |
| Gia hạn #6 đến `2026-12-26` | 409 | `Maximum extension limit (2) reached`. |
| `GET /rentals/6` | 200 | Hạn mới `2026-12-25`, lịch sử có hai bản ghi, lần lượt 240.000 đ và 120.000 đ. |

Truy vấn MySQL `SELECT rental_id, old_end_date, new_end_date, added_days, fee, created_at FROM extension_logs ORDER BY id` trả bốn bản ghi:

```text
6 | 2026-12-22 | 2026-12-24 | 2 |  240000 | 2026-12-21
4 | 2026-12-25 | 2026-12-27 | 2 |  300000 | 2026-12-21
1 | 2026-12-23 | 2026-12-28 | 5 | 1380000 | 2026-12-21
6 | 2026-12-24 | 2026-12-25 | 1 |  120000 | 2026-12-21
```

---

## 4. Bằng chứng chạy thật – mục 4.3 (Trả máy và báo cáo)

Các dòng `Trả` gửi `POST /rentals/{id}/return`. Ba đơn #10, #11 và #7 đều trả về `status=RETURNED` và `returnedDate=2026-12-21`.

| Yêu cầu gửi đi | HTTP | Kết quả nhận được |
| --- | --- | --- |
| Trả #10 với `{"damageFee":900000}` | 200 | Trễ 2 ngày, `lateFee=300000`, `damageFee=900000`, `refundAmount=0`, `extraCharge=200000`. |
| Trả #11 với `{}` | 200 | Trễ 5 ngày, `lateFee=1200000` chạm trần cọc, phí hư hỏng, hoàn cọc và thu thêm đều bằng 0. |
| Trả #7 bỏ trống nội dung | 200 | Trả sớm 2 ngày, `rentalFee=600000`, `lateFee=0`, `damageFee=0`, `refundAmount=400000`, `extraCharge=0`. |
| Trả #3 với `damageFee` lần lượt là `-1`, `"100"`, `1.5`, `2147483648` | 400 | Cả bốn yêu cầu trả `damageFee must be a non-negative integer VND amount`. |
| Trả #2 với `{}` | 409 | `Only PICKED_UP rentals can be returned`. |
| Trả #99999 với `{}` | 404 | `Rental not found`. |
| `POST /rentals/10/pickup`, `POST /rentals/10/extend` với `{"newEndDate":"2026-12-22"}`, và trả lại #10 với `{}` | 409 | Cả ba thao tác bị chặn sau khi đơn đã trả. |
| `GET /reports/returns?from=2026-12-01&to=2026-12-20` | 200 | 5 đơn đã trả, 3 đơn trễ, 60%, doanh thu 4.280.000 đ. |
| `GET /reports/returns?from=2026-12-21&to=2026-12-21` | 200 | 3 đơn đã trả, 2 đơn trễ, 67%, doanh thu 5.950.000 đ. |
| `GET /reports/returns?from=2027-01-01&to=2027-01-02` | 200 | Số đơn, số trễ, tỷ lệ và doanh thu đều bằng 0. |
| `GET /reports/returns` | 400 | `from must be a valid YYYY-MM-DD date`. |
| `GET /reports/returns?from=2026-13-01&to=2026-12-21` | 400 | `from is not a valid calendar date`. |
| `GET /reports/returns?from=2026-12-22&to=2026-12-21` | 400 | `from must not be after to`. |

Sau khi chạy báo cáo, thêm hai đơn `PICKED_UP` cho thiết bị #4 vào schema kiểm thử. Thiết bị có giá ngày 150.000 đ và cọc 600.000 đ. Trả mỗi đơn với `{}` để kiểm hai mức phí chưa chạm cọc:

| Đơn kiểm thử | Ngày hết hạn | HTTP | Kết quả nhận được |
| --- | --- | --- | --- |
| #22 | `2026-12-20` | 200 | Trễ 1 ngày, `lateFee=75000`, `refundAmount=525000`. |
| #23 | `2026-12-18` | 200 | Trễ 3 ngày, `lateFee=300000`, `refundAmount=300000`. |

### Kiểm tra giao diện Chromium và hồi quy

- Lọc ngày 22/12, loại ống kính và trạng thái đang thuê. Bảng hiển thị đúng hai đơn #6 và #7. Nhận máy cho #1, thấy hàng chuyển sang **Đang thuê**.
- Gia hạn #1 đến 28/12, thấy phí 1.380.000 đ. Tải lại trang và mở chi tiết, dòng lịch sử vẫn xuất hiện. Trên schema kiểm HTTP, khởi động lại backend rồi gọi `GET /rentals/6`, hai bản ghi vẫn còn.
- Trả #10 với phí hư hỏng 750.000 đ. Giao diện hiển thị **Đã trả** và thu thêm 50.000 đ. Khoảng báo cáo 10–20/12 hiển thị 4 đơn, 3 đơn trễ, 75% và doanh thu 2.880.000 đ.
- Tạo đơn cho thiết bị #6 từ 30–31/12 trên giao diện. Đơn xuất hiện trong bảng với phí 200.000 đ. Luồng thành công không phát sinh lỗi console hay lỗi JavaScript.
- Qua API, `POST /rentals` cho thiết bị #6 từ `2027-01-01` đến `2027-01-02` tạo đơn #21, HTTP 201, phí 200.000 đ. Đặt tiếp thiết bị đó từ `2027-01-02` đến `2027-01-03` trả HTTP 409 và `Device is already rented in this period`.

---

## 5. Phản biện mã agent – mục 4.4 (`sample-agent.diff`)

| STT | Đoạn mã lỗi | Hậu quả khi chạy thật (ví dụ bằng dữ liệu mẫu) | Cách sửa đúng |
|---|---|---|---|
| 1 | `getExtensionCount() > MAX_EXTENSION_COUNT` | Đơn #9 đã gia hạn hai lần. Yêu cầu đổi ngày kết thúc từ `2026-12-29` sang `2026-12-30` lọt qua điều kiện `2 > 2`, làm số lần tăng thành 3. | Dùng `>= MAX_EXTENSION_COUNT` và trả `409` khi đã đạt hai lần. |
| 2 | `other.getStartDate().isBefore(newEndDate) && other.getEndDate().isAfter(oldEndDate)` | Gia hạn đơn #4 từ `2026-12-25` đến `2026-12-28`. Đơn #5 cùng thuê thiết bị #4 và bắt đầu đúng `2026-12-28`, nên điều kiện `isBefore` bỏ sót ngày xung đột. | So giao hai khoảng đóng. Dùng `periodsOverlap(oldEndDate.plusDays(1), newEndDate, other.getStartDate(), other.getEndDate())` với đơn khác đang giữ cùng thiết bị. Nếu giao, trả `409`. |
| 3 | Nhánh `addedDays > 3` tính `Math.round(dailyRate * 0.8 * addedDays)` | Gia hạn đơn #1 từ `2026-12-23` đến `2026-12-28`, thêm 5 ngày với giá 300.000 đ/ngày. Bản diff tính 1.200.000 đ, thấp hơn mức đúng 1.380.000 đ. | Tính ba ngày đầu theo 100% và hai ngày còn lại theo 80%, rồi làm tròn tổng phí đến đồng. |

---

## 6. Git, phạm vi sửa và build (mục 4.5)

Các thay đổi nằm trong quy ước và đặc tả, mã backend, frontend, kiểm thử nghiệp vụ và phiếu nộp. Diff mẫu và SQL khởi tạo giữ theo starter kit. Git bỏ qua `.env`, thư mục build, cache Gradle và `node_modules`.

Chạy `./gradlew.bat test --rerun-tasks --console=plain` từ `backend/` với Temurin 17. Kết quả `BUILD SUCCESSFUL`, 8 bài kiểm thử, 0 lỗi, 0 bỏ qua.

Kết quả `npm run build` từ `frontend/`:

```text
vite v5.4.21 building for production...
transforming...
✓ 32 modules transformed.
rendering chunks...
computing gzip size...
dist/index.html                   0.42 kB │ gzip:  0.29 kB
dist/assets/index-DjE8kS3S.css    1.29 kB │ gzip:  0.60 kB
dist/assets/index-D0pO9pfE.js   151.12 kB │ gzip: 48.69 kB
✓ built in 364ms
```

Ảnh chụp trạng thái Git tại commit `6b86e4f`, sau khi ghi xong bằng chứng và trước khi chép kết quả lệnh vào phiếu:

```text
> git log --oneline
6b86e4f docs: record live LensHub verification and code review
6d7c63d feat: settle equipment returns and report revenue
1f84bd7 feat: extend rentals and persist fee history
a08f1e9 feat: fix rental filters and add pickup
54a7f06 docs: define LensHub rules and verification plan
7d456d9 chore: add original LensHub starter kit

> git diff --stat 7d456d9 HEAD
 lenshub-rental/AGENTS.md                           |  10 ++
 lenshub-rental/PLAN.md                             |  12 ++
 lenshub-rental/SPEC.md                             |  35 +++++
 .../com/lenshub/controller/RentalController.java   |  26 +++-
 .../com/lenshub/controller/ReportController.java   |  18 +++
 .../java/com/lenshub/dto/ExtendRentalRequest.java  |   8 ++
 .../main/java/com/lenshub/model/ExtensionLog.java  |  51 +++++++
 .../com/lenshub/repository/DeviceRepository.java   |   8 ++
 .../lenshub/repository/ExtensionLogRepository.java |   9 ++
 .../com/lenshub/repository/RentalRepository.java   |  11 ++
 .../java/com/lenshub/service/RentalService.java    | 152 ++++++++++++++++++++-
 .../com/lenshub/service/RentalServiceTest.java     |  79 +++++++++++
 lenshub-rental/frontend/src/App.jsx                | 120 ++++++++++++++--
 lenshub-rental/frontend/src/api/rentalsApi.js      |  27 +++-
 lenshub-rental/frontend/src/styles.css             |   7 +
 submission.md                                      | 130 +++++++++++++-----
 16 files changed, 645 insertions(+), 58 deletions(-)

> git status
On branch main
nothing to commit, working tree clean
```

### Chạy lại trên Windows

Sau khi chuẩn bị schema MySQL theo `database/init.sql` và điền `.env` từ `.env.example`, mở hai terminal trong `lenshub-rental`. Chọn JDK 17 cho terminal chạy backend.

```powershell
Set-Location backend
.\gradlew.bat bootRun
```

```powershell
Set-Location frontend
npm ci
npm run dev
```

Mở `http://localhost:5173` và kiểm tra ngày hệ thống `2026-12-21`.

## 7. Rà soát lại toàn bộ bài Đề 02

Lần rà soát này thực hiện trên LensHub trong workspace Đề 02. Remote `origin` được đối chiếu với `git@github-work:PhamVietAn/HN-KS24-CNTT2_AIDD_Hackathon01_De02.git`. Các bảng ở mục 2–6 giữ kết quả của lần triển khai ban đầu. Bằng chứng bên dưới ghi nhận lần kiểm tra bổ sung trên schema MySQL riêng, dùng `init.sql` gốc rồi thêm dữ liệu kiểm thử có ID, giá ngày và cọc khác bộ mẫu.

Kết quả chạy cuối đạt **95/95 yêu cầu HTTP** và các đối chiếu dữ liệu kèm theo. Lịch sử gia hạn được đọc lại sau khi khởi động lại tiến trình Java.

### Kết quả đối chiếu với đề

| Yêu cầu | Kết quả kiểm chứng | Bằng chứng |
| --- | --- | --- |
| 4.1 · Lọc ngày, loại, trạng thái, nhận máy | Bao gồm ngày kết thúc, kết hợp ba bộ lọc, dữ liệu sai trả 400, nhận trong kỳ thuê, chặn sai trạng thái và ID thiếu. | [Yêu cầu HTTP và phản hồi](docs/evidence/api-recheck.json) |
| 4.2 · Gia hạn và lưu lịch sử | Kiểm các mức 1–7 ngày với giá lẻ 5.011 đ/ngày, biên trùng lịch, tối đa hai lần, dữ liệu cũ có số lượt, đơn huỷ giải phóng lịch và lịch sử sau khởi động lại JVM. | [Kết quả API và lịch sử MySQL](docs/evidence/api-recheck.json) |
| 4.3 · Trả máy và báo cáo | Kiểm ngày trễ 0/1/2/3/12, giá lẻ, trần cọc, hoàn cọc, thu thêm, trả sớm, phí sai, báo cáo hai đầu, tỷ lệ làm tròn và khoảng trống. | [Kết quả API](docs/evidence/api-recheck.json) |
| Tạo đơn và thao tác đồng thời | Tạo đơn theo kỳ thuê tính cả hai đầu, chặn trùng lịch, quá 14 ngày, tên rỗng hoặc quá dài. Bốn yêu cầu đặt cùng thiết bị và kỳ thuê có đúng một thành công, ba trả 409. Ba yêu cầu gia hạn đến cùng ngày có đúng một cập nhật và một bản ghi lịch sử. | [Kết quả API](docs/evidence/api-recheck.json) |
| Thuê lại sau trả máy | Đơn cũ đã trả bị chặn nhận máy hoặc gia hạn. Tạo đơn mới cho thiết bị #6 trong kỳ 21–23/12 sau khi trả sớm #7 thành công, HTTP 201, phí 300.000 đ. | Ca `returned device can be rented with a new order` trong [kết quả API](docs/evidence/api-recheck.json) |
| Giao diện React | Tạo, lọc, nhận máy, gia hạn, lịch sử sau tải trang, trả và báo cáo chạy được. Chromium có 0 lỗi JavaScript hoặc console trong các luồng thành công. Viewport 390 px cuộn bảng trong thẻ, trang vừa màn hình. | [Kết quả trình duyệt](docs/evidence/ui-recheck.json), [ảnh LensHub tại local](docs/evidence/lenshub-desktop.png) |
| 4.4 · Phản biện diff mẫu | Đối chiếu ba lỗi ở mục 5 với quy tắc và bản diff. Tệp mẫu giữ cùng nội dung commit starter. | Mục 5 và kết quả Git |
| Kiểm thử và build | 9 kiểm thử Java đạt, 0 failures/errors/skipped. Gradle test và bootJar thành công. React build thành công, 32 modules. | [Kết quả unit](docs/evidence/unit-recheck.json), [Gradle](docs/evidence/backend-recheck.txt), [React](docs/evidence/frontend-recheck.txt) |
| Chạy local | Backend khởi động qua `gradlew.bat bootRun` ở cổng 8080. Frontend `localhost:5173` trả đúng LensHub, TODAY 21/12/2026, 6 thiết bị và 20 đơn hiện có. | [Kiểm tra startup](docs/evidence/local-startup.json) |

### Lỗi tìm thấy và đã sửa

Tên khách dài 101 ký tự trước đây vượt chiều dài cột `customer_name`, khiến `POST /api/rentals` trả 500. [Phản hồi trước sửa](docs/evidence/review-finding-before.json) ghi lại ca lỗi thật. Backend nay kiểm giới hạn sau khi trim và trả 400 trước khi ghi database. Frontend giới hạn ô tên khách ở 100 ký tự. Thêm kiểm thử hồi quy `oversizedCustomerNameIsRejectedBeforeDatabaseWrite` và chạy lại toàn bộ bộ kiểm API.

Các thay đổi sửa lỗi lần này nằm ở `RentalService.java`, `RentalServiceTest.java` và `App.jsx`, kèm đặc tả và bằng chứng kiểm chứng. Những thao tác kiểm có ghi dữ liệu đều dùng schema riêng. Giữ `.env`, `database/init.sql` và `sample-agent.diff` theo cấu hình và tài nguyên ban đầu. Các tệp build và mật khẩu được bỏ qua trong Git.

[Kết quả rà soát Git](docs/evidence/git-recheck.txt) lưu remote, lịch sử commit, diff so với starter, trạng thái sạch tại commit `49951c6`, kiểm tra whitespace và hash của diff mẫu. Snapshot được ghi trước commit bổ sung chính tệp bằng chứng này.

Đề ghi công cụ Antigravity IDE. Quá trình triển khai và kiểm chứng trong phiên này dùng Codex, đã khai báo tại mục 1. Đây là thông tin công cụ thực tế để người chấm đối chiếu quy định môn học.
