# Quy ước triển khai LensHub

- Dùng Java 17, Spring Boot hiện có, MySQL 8 và React/Vite hiện có. Dùng Gradle Wrapper và npm lockfile của dự án.
- Xử lý ngày, giá, trạng thái và kiểm tra trùng lịch ở backend. React gọi API, hiển thị dữ liệu, thông báo lỗi từ API và tải lại danh sách sau thao tác thành công.
- Dùng ngày `YYYY-MM-DD`, tính cả hai đầu của kỳ thuê. Đọc ngày nghiệp vụ từ `LENSHUB_TODAY`. Mọi số tiền lưu và trả dưới dạng số nguyên VND.
- Dùng `ApiException` và cấu trúc `{"error":"..."}`. Kiểm tra ca hợp lệ và ca lỗi 400, 404, 409 qua HTTP tùy từng thao tác.
- Dùng một giao dịch cho cập nhật gia hạn và ghi lịch sử. Kiểm tra trùng lịch cùng thiết bị với các trạng thái `RESERVED` và `PICKED_UP`.
- Đặt tên lớp, hàm, biến và bảng bằng tiếng Anh. Dùng các lớp và điểm vào hiện có khi phù hợp. Giữ thông báo giao diện bằng tiếng Việt.
- Dùng schema MySQL riêng để kiểm thử với dữ liệu mẫu. Giữ `init.sql` gốc chạy được và giữ `sample-agent.diff` nguyên bản.
- Sau mỗi nhóm, chạy các ca trong `PLAN.md` phù hợp phần đã làm. Ghi lệnh, HTTP status và dữ liệu nhận được. Giữ `.env`, thư mục build và `node_modules` ngoài Git.
