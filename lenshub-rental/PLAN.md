# Kế hoạch triển khai và kiểm chứng

Giữ commit đầu tiên là starter kit gốc. Đọc đề, khảo sát mã và chốt quy ước, đặc tả, kế hoạch trước khi giao từng nhóm sửa mã. Chuẩn bị MySQL với dữ liệu mẫu trong schema kiểm thử riêng. Kiểm tra `/api/health` trả đúng ngày nghiệp vụ trước các ca chạy thật.

| Bước | Phần triển khai | Cách kiểm |
| --- | --- | --- |
| 1 · 4.1 | Sửa lọc ngày, thêm lọc loại và thao tác nhận máy qua API và React. | Lọc `2026-12-22` phải thấy đơn #3 và #6. Kết hợp ba bộ lọc. Gửi ngày và loại sai. Nhận đơn #1 thành công, thử lại đơn này, đơn chưa đến hạn và ID không tồn tại. |
| 2 · 4.2 | Gia hạn, kiểm tra lịch giữ thiết bị và lưu lịch sử qua MySQL, API, React. | Thêm 1–3 và 4–7 ngày. Thử ngày sai, quá 7 ngày, quá hạn, lượt thứ ba, trạng thái cấm và ID không tồn tại. Dùng #4 gia hạn đến 28/12 để kiểm lịch chạm #5. Kiểm đơn đã huỷ, đọc lại lịch sử sau tải lại và đối chiếu với MySQL. |
| 3 · 4.3 | Trả máy, quyết toán và báo cáo ngày qua API và React. | Dùng #10 và #11 cho phí trễ hai mức và chạm trần cọc. Thử phí hư hỏng hợp lệ, phí âm hoặc sai kiểu, đơn chưa nhận và ID không tồn tại. Trả sớm theo `SPEC.md`, kiểm nhận/gia hạn sau trả. So báo cáo khoảng ngày mẫu, khoảng trống và tham số lỗi. |
| 4 · Bàn giao | Phản biện diff mẫu và điền phiếu nộp. | Ghi lệnh và kết quả thật. Kiểm tra tạo đơn, chặn trùng lịch, build frontend và thao tác chính trên trình duyệt. Đối chiếu `git log`, `git diff --stat`, `git status` và xác nhận `.env` bị bỏ qua trước khi đẩy. |

Commit theo từng nhóm chức năng. Ghi ID mẫu hoặc ID tạo được trong bước kiểm chứng, tránh dùng ID mẫu làm điều kiện nghiệp vụ trong ứng dụng.
