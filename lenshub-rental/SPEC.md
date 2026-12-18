# Đặc tả LensHub

Ngày hiện tại của nghiệp vụ lấy từ `LENSHUB_TODAY`, seed đặt `2026-12-21`. Kỳ thuê tính cả ngày bắt đầu và kết thúc. `RESERVED` và `PICKED_UP` giữ lịch thiết bị. API dùng `400` cho đầu vào sai, `404` cho đơn không tồn tại, `409` cho xung đột quy tắc hoặc trạng thái. Lỗi có trường `error`.

## 1. Lọc đơn và nhận máy

`GET /api/rentals` nhận `status`, `category` và `date`. Các bộ lọc có thể kết hợp và kết quả tăng dần theo ID. Trả đơn kết thúc đúng ngày lọc. Ngày phải là ngày lịch thực tế theo `YYYY-MM-DD`. Loại thiết bị chỉ nhận `CAMERA` hoặc `LENS`. Trả `400` khi giá trị bộ lọc sai.

`POST /api/rentals/{id}/pickup` đổi `RESERVED` thành `PICKED_UP` nếu hôm nay nằm trong kỳ thuê, tính cả hai đầu. Đơn chưa đến ngày nhận, hết kỳ thuê hoặc sai trạng thái trả `409`. ID không tồn tại trả `404`. Giao diện có bộ lọc loại và nút **Nhận máy**.

## 2. Gia hạn và xem lịch sử

`POST /api/rentals/{id}/extend` nhận `newEndDate`. Chỉ `RESERVED` và `PICKED_UP` còn hạn được gia hạn, tối đa hai lần. Thêm từ 1 đến 7 ngày sau hạn hiện tại. Khoảng bổ sung từ ngày sau hạn cũ đến hạn mới không được chạm bất kỳ ngày nào của đơn giữ cùng thiết bị. Ví dụ đơn khác bắt đầu đúng ngày trả mới vẫn trả `409`. Đơn đã trả hoặc huỷ không giữ lịch.

Phí của mỗi lần là số ngày trong ba ngày đầu nhân giá ngày, cộng số ngày còn lại nhân 80% giá ngày. Làm tròn đến đồng. Phí lần này cộng vào `extensionFee`, số lần tăng một và ngày kết thúc đổi. Trong cùng giao dịch, lưu ID đơn, ngày cũ, ngày mới, số ngày thêm, phí và ngày thực hiện. Phản hồi có `rental`, `fee`, `history`. `GET /api/rentals/{id}` trả chi tiết và lịch sử từ MySQL. Với đơn mẫu có tổng phí và số lượt gia hạn cũ, giữ nguyên tổng đã lưu và chỉ hiển thị các lượt có bản ghi chi tiết. Giao diện hỗ trợ gia hạn và xem lịch sử sau khi tải lại.

## 3. Trả máy và báo cáo

`POST /api/rentals/{id}/return` chỉ nhận đơn `PICKED_UP`. `damageFee` mặc định bằng 0. Phí âm, thập phân hoặc sai kiểu trả `400`. Số ngày trễ bằng `max(0, TODAY − endDate)`. Hai ngày trễ đầu tính 50% giá ngày, các ngày tiếp theo tính 100%. Làm tròn tổng đến đồng, giới hạn bằng tiền cọc. Hoàn cọc bằng `max(0, deposit − lateFee − damageFee)` và thu thêm bằng `max(0, lateFee + damageFee − deposit)`. Lưu các số tiền, ngày trả, trạng thái `RETURNED` và trả lại đơn. Nhận hoặc gia hạn đơn đã trả trả `409`.

### Quyết định trả máy sớm

**Câu hỏi.** Khách trả trước ngày kết thúc thì cửa hàng có hoàn phí cho ngày chưa dùng không?

**Quyết định.** Cho phép trả sớm. Giữ tiền thuê và phí gia hạn đã chốt cho kỳ đặt. Phí trễ bằng 0. Quyết toán tiền cọc theo phí hư hỏng và giải phóng lịch giữ máy khi đơn chuyển sang `RETURNED`.

**Lý do.** Cửa hàng đã giữ thiết bị cho khách trong kỳ cam kết. Tiền thuê của kỳ đặt và tiền cọc bảo đảm được quyết toán riêng.

**Ca kiểm.** Với dữ liệu mẫu ban đầu, trả đơn #7 ngày 21/12/2026 trước hạn 23/12/2026, bỏ trống phí hư hỏng. Trạng thái thành `RETURNED`, phí thuê vẫn 600.000 đ, phí trễ 0 đ và hoàn đủ cọc 400.000 đ.

`GET /api/reports/returns?from=YYYY-MM-DD&to=YYYY-MM-DD` thống kê đơn `RETURNED` có ngày trả thuộc khoảng, gồm hai đầu. Thiếu ngày, sai định dạng hoặc đảo thứ tự trả `400`. Số đơn trễ dựa trên ngày trả sau hạn. Tỷ lệ bằng số đơn trễ chia số đã trả, nhân 100 và làm tròn đến phần trăm nguyên. Tổng doanh thu gồm phí thuê, phí gia hạn, phí trễ và phí hư hỏng. Khoảng trống trả các chỉ số bằng 0. Giao diện cho nhập khoảng ngày và xem báo cáo.

## 4. Phạm vi

Giữ hành vi xem thiết bị, tạo đơn, chặn trùng lịch và lọc trạng thái của starter kit. Phạm vi bài này gồm 4.1–4.3, phản biện bản diff mẫu và bàn giao. Các chức năng quản trị thiết bị, xác thực, thu tiền thực tế, sửa hoặc huỷ đơn và xuất tệp báo cáo nằm ngoài phạm vi.

Khi tạo đơn, tên khách được cắt khoảng trắng hai đầu, cần có nội dung và dài tối đa 100 ký tự theo cột `customer_name` hiện có. Tên vượt giới hạn trả `400` trước khi ghi MySQL. Sau khi trả máy, có thể tạo đơn mới cho cùng thiết bị nếu các ngày mới còn trống.
