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
