import { useEffect, useRef, useState } from "react";
import { createRental, fetchDevices, fetchHealth, fetchRentals, pickUpRental, fetchRentalDetail, extendRental, returnRental, fetchReturnReport } from "./api/rentalsApi";

const INITIAL_FORM = {
  deviceId: "",
  customerName: "",
  startDate: "",
  endDate: "",
};

const STATUS_LABELS = {
  RESERVED: "Đã đặt",
  PICKED_UP: "Đang thuê",
  RETURNED: "Đã trả",
  CANCELLED: "Đã huỷ",
};

const money = (value) => `${Number(value || 0).toLocaleString("vi-VN")} VND`;

export default function App() {
  const [today, setToday] = useState("...");
  const [devices, setDevices] = useState([]);
  const [rentals, setRentals] = useState([]);
  const [form, setForm] = useState(INITIAL_FORM);
  const [filters, setFilters] = useState({ status: "", category: "", date: "" });
  const listRequest = useRef(0);
  const [damageFee, setDamageFee] = useState("");
  const [reportDates, setReportDates] = useState({ from: "", to: "" });
  const [report, setReport] = useState(null);
  const [detail, setDetail] = useState(null);
  const [newEndDate, setNewEndDate] = useState("");
  const [busy, setBusy] = useState(false);
  const [banner, setBanner] = useState(null);

  async function refreshList(nextFilters = filters) {
    const request = ++listRequest.current;
    try {
      const [healthData, rentalsData] = await Promise.all([fetchHealth(), fetchRentals(nextFilters)]);
      if (request !== listRequest.current) return;
      setToday(healthData.today);
      setRentals(rentalsData.rentals);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  useEffect(() => {
    refreshList();
    fetchDevices()
      .then((data) => {
        setDevices(data.devices);
        setForm((previous) => ({ ...previous, deviceId: previous.deviceId || String(data.devices[0]?.id || "") }));
      })
      .catch((err) => setBanner({ type: "err", text: err.message }));
  }, []);

  async function handleCreate(event) {
    event.preventDefault();
    try {
      const data = await createRental({ ...form, deviceId: Number(form.deviceId) });
      setBanner({ type: "ok", text: `Đã tạo đơn #${data.rental.id}` });
      setForm({ ...INITIAL_FORM, deviceId: String(devices[0]?.id || "") });
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handlePickup(id) {
    try {
      await pickUpRental(id);
      setBanner({ type: "ok", text: `Đã nhận máy cho đơn #${id}` });
      await refreshList();
    } catch (err) { setBanner({ type: "err", text: err.message }); }
  }

  async function showDetail(id) {
    try { setDetail(await fetchRentalDetail(id)); setNewEndDate(""); setDamageFee(""); }
    catch (err) { setBanner({ type: "err", text: err.message }); }
  }

  async function handleExtend(event) {
    event.preventDefault();
    setBusy(true);
    try {
      const data = await extendRental(detail.rental.id, newEndDate);
      setDetail(data);
      setBanner({ type: "ok", text: `Gia hạn thành công. Phí lần này: ${money(data.fee)}` });
      setNewEndDate("");
      await refreshList();
    } catch (err) { setBanner({ type: "err", text: err.message }); }
    finally { setBusy(false); }
  }

  async function handleReturn(event) {
    event.preventDefault(); setBusy(true);
    try {
      const data = await returnRental(detail.rental.id, damageFee);
      setDetail({ ...detail, rental: data.rental });
      setBanner({ type: "ok", text: `Đã trả máy. Hoàn cọc: ${money(data.rental.refundAmount)} · Thu thêm: ${money(data.rental.extraCharge)}` });
      setReport(null);
      await refreshList();
    } catch (err) { setBanner({ type: "err", text: err.message }); }
    finally { setBusy(false); }
  }

  async function handleReport(event) {
    event.preventDefault();
    try { setReport(await fetchReturnReport(reportDates.from, reportDates.to)); }
    catch (err) { setReport(null); setBanner({ type: "err", text: err.message }); }
  }

  function changeFilter(field, value) {
    const next = { ...filters, [field]: value };
    setFilters(next);
    refreshList(next);
  }

  return (
    <div>
      <h1>LensHub</h1>
      <div className="meta">Quản lý thuê thiết bị chụp ảnh · Ngày hệ thống: {today}</div>

      {banner && <div className={`banner ${banner.type}`}>{banner.text}</div>}

      <div className="card">
        <h3>Tạo đơn thuê</h3>
        <form className="form-grid" onSubmit={handleCreate}>
          <select required aria-label="Thiết bị thuê" value={form.deviceId} onChange={(e) => setForm({ ...form, deviceId: e.target.value })}>
            {devices.map((device) => (
              <option key={device.id} value={device.id}>
                {device.name} ({money(device.dailyRate)}/ngày)
              </option>
            ))}
          </select>
          <input
            required maxLength={100} aria-label="Tên khách" placeholder="Tên khách"
            value={form.customerName}
            onChange={(e) => setForm({ ...form, customerName: e.target.value })}
          />
          <span />
          <label>
            Từ ngày <input required type="date" value={form.startDate} onChange={(e) => setForm({ ...form, startDate: e.target.value })} />
          </label>
          <label>
            Đến ngày <input required type="date" value={form.endDate} onChange={(e) => setForm({ ...form, endDate: e.target.value })} />
          </label>
          <button type="submit">Tạo đơn</button>
        </form>
      </div>

      <section className="card" aria-label="Báo cáo trả máy">
        <h3>Báo cáo trả máy</h3>
        <form className="filter-row" onSubmit={handleReport}>
          <label>Từ ngày <input required type="date" value={reportDates.from} onChange={(e) => setReportDates({ ...reportDates, from: e.target.value })} /></label>
          <label>Đến ngày <input required type="date" value={reportDates.to} onChange={(e) => setReportDates({ ...reportDates, to: e.target.value })} /></label>
          <button>Xem báo cáo</button>
        </form>
        {report && <div aria-live="polite"><p>Đã trả: {report.returnedCount} · Trả trễ: {report.lateCount} · Tỷ lệ trễ: {report.lateRate}%</p><p>Doanh thu: {money(report.revenue)}</p></div>}
      </section>

      {detail && <section className="card" aria-label="Chi tiết đơn thuê">
        <h3>Đơn #{detail.rental.id} · {detail.rental.device.name}</h3>
        <p>Hạn hiện tại: {detail.rental.endDate} · Đã gia hạn {detail.rental.extensionCount}/2 lần · Tổng phí gia hạn: {money(detail.rental.extensionFee)}</p>
        {["RESERVED", "PICKED_UP"].includes(detail.rental.status) && <form onSubmit={handleExtend}>
          <label>Ngày trả mới <input required type="date" value={newEndDate} onChange={(e) => setNewEndDate(e.target.value)} /></label>{" "}
          <button disabled={busy}>Gia hạn</button>
        </form>}
        {detail.rental.status === "PICKED_UP" && <form onSubmit={handleReturn}>
          <h4>Trả máy và quyết toán</h4>
          <label>Phí hư hỏng (VND) <input type="number" min="0" max="2147483647" step="1" value={damageFee} placeholder="0" onChange={(e) => setDamageFee(e.target.value)} /></label>{" "}
          <button disabled={busy}>Trả máy</button>
          <p>Trả sớm giữ nguyên phí thuê và phí gia hạn đã chốt.</p>
        </form>}
        {detail.rental.status === "RETURNED" && <p>Ngày trả: {detail.rental.returnedDate} · Phí trễ: {money(detail.rental.lateFee)} · Hư hỏng: {money(detail.rental.damageFee)} · Hoàn cọc: {money(detail.rental.refundAmount)} · Thu thêm: {money(detail.rental.extraCharge)}</p>}
        <h4>Lịch sử gia hạn</h4>
        {detail.history.length === 0 ? <p>Chưa có bản ghi chi tiết. Tổng lượt cũ được giữ theo dữ liệu đã lưu.</p> :
          <ul>{detail.history.map((entry) => <li key={entry.id}>{entry.createdAt}: {entry.oldEndDate} → {entry.newEndDate} · +{entry.addedDays} ngày · {money(entry.fee)}</li>)}</ul>}
        <button className="secondary" onClick={() => setDetail(null)}>Đóng chi tiết</button>
      </section>}

      <div className="card">
        <div className="filter-row">
          <select aria-label="Loại thiết bị" value={filters.category} onChange={(e) => changeFilter("category", e.target.value)}>
            <option value="">Tất cả loại</option><option value="CAMERA">Máy ảnh</option><option value="LENS">Ống kính</option>
          </select>
          <select aria-label="Trạng thái" value={filters.status} onChange={(e) => changeFilter("status", e.target.value)}>
            <option value="">Tất cả trạng thái</option>
            {Object.entries(STATUS_LABELS).map(([value, label]) => (
              <option key={value} value={value}>{label}</option>
            ))}
          </select>
          <label>
            Đang thuê vào ngày <input type="date" value={filters.date} onChange={(e) => changeFilter("date", e.target.value)} />
          </label>
        </div>
        <table>
          <thead>
            <tr>
              <th>ID</th><th>Thiết bị</th><th>Khách</th><th>Thời gian</th><th>Tiền thuê</th><th>Cọc</th><th>Trạng thái</th><th>Thao tác</th>
            </tr>
          </thead>
          <tbody>
            {rentals.map((rental) => (
              <tr key={rental.id}>
                <td>{rental.id}</td>
                <td>{rental.device?.name}</td>
                <td>{rental.customerName}</td>
                <td>{rental.startDate} → {rental.endDate}</td>
                <td>{money(rental.rentalFee + rental.extensionFee)}</td>
                <td>{money(rental.deposit)}</td>
                <td>{STATUS_LABELS[rental.status] || rental.status}</td>
                <td className="actions">{rental.status === "RESERVED" && <button onClick={() => handlePickup(rental.id)}>Nhận máy</button>}
                  <button className="secondary" onClick={() => showDetail(rental.id)}>Chi tiết / Gia hạn / Trả máy</button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}
