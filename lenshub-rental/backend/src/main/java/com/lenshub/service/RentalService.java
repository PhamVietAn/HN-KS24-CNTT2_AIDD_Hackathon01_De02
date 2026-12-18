package com.lenshub.service;

import com.lenshub.dto.CreateRentalRequest;
import com.lenshub.exception.ApiException;
import com.lenshub.model.Device;
import com.lenshub.model.DeviceCategory;
import com.lenshub.model.ExtensionLog;
import com.lenshub.model.Rental;
import com.lenshub.model.RentalStatus;
import com.lenshub.repository.DeviceRepository;
import com.lenshub.repository.ExtensionLogRepository;
import com.lenshub.repository.RentalRepository;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RentalService {
  public static final int MAX_RENTAL_DAYS = 14;
  private static final List<RentalStatus> ACTIVE_STATUSES = List.of(RentalStatus.RESERVED, RentalStatus.PICKED_UP);

  private final RentalRepository rentalRepository;
  private final DeviceRepository deviceRepository;
  private final ExtensionLogRepository extensionLogRepository;
  private final String configuredToday;

  public RentalService(
      RentalRepository rentalRepository,
      DeviceRepository deviceRepository,
      ExtensionLogRepository extensionLogRepository,
      @Value("${lenshub.today:2026-12-21}") String configuredToday) {
    this.rentalRepository = rentalRepository;
    this.deviceRepository = deviceRepository;
    this.extensionLogRepository = extensionLogRepository;
    this.configuredToday = configuredToday;
  }

  public LocalDate getToday() {
    return LocalDate.parse(configuredToday);
  }

  public LocalDate parseStrictDate(String rawDate, String fieldName) {
    if (rawDate == null || !rawDate.matches("^\\d{4}-\\d{2}-\\d{2}$")) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a valid YYYY-MM-DD date");
    }
    try {
      return LocalDate.parse(rawDate);
    } catch (DateTimeParseException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " is not a valid calendar date");
    }
  }

  /** Both periods include their first and last day. */
  public static boolean periodsOverlap(LocalDate startA, LocalDate endA, LocalDate startB, LocalDate endB) {
    return !startA.isAfter(endB) && !startB.isAfter(endA);
  }

  public List<Device> listDevices() {
    return deviceRepository.findAllByOrderByIdAsc();
  }

  public List<Rental> listRentals(String statusFilter, String categoryFilter, String dateFilter) {
    RentalStatus status = null;
    if (statusFilter != null && !statusFilter.isEmpty()) {
      try {
        status = RentalStatus.valueOf(statusFilter);
      } catch (IllegalArgumentException ex) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid status filter");
      }
    }

    DeviceCategory category = null;
    if (categoryFilter != null && !categoryFilter.isEmpty()) {
      try { category = DeviceCategory.valueOf(categoryFilter); }
      catch (IllegalArgumentException ex) { throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid category filter"); }
    }
    List<Rental> rentals = rentalRepository.findAllByOrderByIdAsc();
    if (category != null) {
      final DeviceCategory target = category;
      rentals = rentals.stream().filter(r -> r.getDevice().getCategory() == target).toList();
    }
    if (status != null) {
      final RentalStatus targetStatus = status;
      rentals = rentals.stream().filter(r -> r.getStatus() == targetStatus).toList();
    }
    if (dateFilter != null && !dateFilter.isEmpty()) {
      final LocalDate targetDate = parseStrictDate(dateFilter, "date");
      rentals = rentals.stream()
          .filter(r -> !r.getStartDate().isAfter(targetDate) && !r.getEndDate().isBefore(targetDate))
          .toList();
    }
    return rentals;
  }

  private boolean hasConflict(Long deviceId, LocalDate start, LocalDate end) {
    return rentalRepository.findByDeviceIdAndStatusIn(deviceId, ACTIVE_STATUSES).stream()
        .anyMatch(other -> periodsOverlap(start, end, other.getStartDate(), other.getEndDate()));
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Rental createRental(CreateRentalRequest request) {
    if (request == null || request.getCustomerName() == null || request.getCustomerName().isBlank()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "customerName is required");
    }
    String customerName = request.getCustomerName().trim();
    if (customerName.length() > 100) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "customerName must contain at most 100 characters");
    }
    if (request.getDeviceId() == null) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "deviceId is required");
    }
    Device device = deviceRepository.findLockedById(request.getDeviceId())
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Device not found"));
    LocalDate startDate = parseStrictDate(request.getStartDate(), "startDate");
    LocalDate endDate = parseStrictDate(request.getEndDate(), "endDate");
    if (startDate.isBefore(getToday())) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "startDate cannot be in the past");
    }
    if (endDate.isBefore(startDate)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "endDate cannot be before startDate");
    }
    long days = ChronoUnit.DAYS.between(startDate, endDate) + 1;
    if (days > MAX_RENTAL_DAYS) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "A rental lasts at most 14 days");
    }
    if (hasConflict(device.getId(), startDate, endDate)) {
      throw new ApiException(HttpStatus.CONFLICT, "Device is already rented in this period");
    }

    Rental rental = new Rental();
    rental.setDevice(device);
    rental.setCustomerName(customerName);
    rental.setStartDate(startDate);
    rental.setEndDate(endDate);
    rental.setRentalFee(checkedMoney(days * device.getDailyRate()));
    rental.setDeposit(device.getDeposit());
    rental.setStatus(RentalStatus.RESERVED);
    return rentalRepository.save(rental);
  }

  @Transactional
  public Rental pickUpRental(Long id) {
    Rental rental = rentalRepository.findLockedById(id)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Rental not found"));
    if (rental.getStatus() != RentalStatus.RESERVED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only RESERVED rentals can be picked up");
    }
    if (getToday().isBefore(rental.getStartDate()) || getToday().isAfter(rental.getEndDate())) {
      throw new ApiException(HttpStatus.CONFLICT, "Pick-up is only allowed during the rental period");
    }
    rental.setStatus(RentalStatus.PICKED_UP);
    return rentalRepository.save(rental);
  }

  @Transactional(readOnly = true)
  public Map<String, Object> getRentalDetail(Long id) {
    Rental rental = rentalRepository.findById(id)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Rental not found"));
    return Map.of("rental", rental, "history", extensionLogRepository.findByRentalIdOrderByIdAsc(id));
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Map<String, Object> extendRental(Long id, String rawNewEndDate) {
    // All scheduling mutations take the device lock first. READ_COMMITTED sees
    // bookings committed while waiting for that lock instead of an old snapshot.
    Long deviceId = rentalRepository.findDeviceId(id)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Rental not found"));
    deviceRepository.findLockedById(deviceId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Device not found"));
    Rental rental = rentalRepository.findLockedById(id)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Rental not found"));
    if (rental.getStatus() != RentalStatus.RESERVED && rental.getStatus() != RentalStatus.PICKED_UP) {
      throw new ApiException(HttpStatus.CONFLICT, "Only active rentals can be extended");
    }
    LocalDate oldEndDate = rental.getEndDate();
    if (oldEndDate.isBefore(getToday())) {
      throw new ApiException(HttpStatus.CONFLICT, "Overdue rentals cannot be extended");
    }
    if (rental.getExtensionCount() >= 2) {
      throw new ApiException(HttpStatus.CONFLICT, "Maximum extension limit (2) reached");
    }
    LocalDate newEndDate = parseStrictDate(rawNewEndDate, "newEndDate");
    long addedDays = ChronoUnit.DAYS.between(oldEndDate, newEndDate);
    if (addedDays < 1 || addedDays > 7) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "One extension must add 1 to 7 days");
    }
    boolean conflict = rentalRepository.findByDeviceIdAndStatusIn(deviceId, ACTIVE_STATUSES).stream()
        .filter(other -> !other.getId().equals(id))
        .anyMatch(other -> periodsOverlap(oldEndDate.plusDays(1), newEndDate, other.getStartDate(), other.getEndDate()));
    if (conflict) {
      throw new ApiException(HttpStatus.CONFLICT, "Device is booked during the extra days");
    }
    long fifths = Math.min(addedDays, 3) * 5 + Math.max(0, addedDays - 3) * 4;
    int fee = checkedMoney((fifths * rental.getDevice().getDailyRate() + 2) / 5);
    rental.setEndDate(newEndDate);
    rental.setExtensionCount(rental.getExtensionCount() + 1);
    rental.setExtensionFee(checkedMoney((long) rental.getExtensionFee() + fee));
    rentalRepository.save(rental);
    ExtensionLog log = new ExtensionLog();
    log.setRentalId(id);
    log.setOldEndDate(oldEndDate);
    log.setNewEndDate(newEndDate);
    log.setAddedDays((int) addedDays);
    log.setFee(fee);
    log.setCreatedAt(getToday());
    extensionLogRepository.save(log);
    return Map.of("rental", rental, "fee", fee, "history", extensionLogRepository.findByRentalIdOrderByIdAsc(id));
  }

  private int checkedMoney(long amount) {
    if (amount < 0 || amount > Integer.MAX_VALUE) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "Amount exceeds supported integer VND range");
    }
    return (int) amount;
  }

  @Transactional
  public Rental returnRental(Long id, com.fasterxml.jackson.databind.JsonNode body) {
    Rental rental = rentalRepository.findLockedById(id)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Rental not found"));
    if (rental.getStatus() != RentalStatus.PICKED_UP) {
      throw new ApiException(HttpStatus.CONFLICT, "Only PICKED_UP rentals can be returned");
    }
    long damageFee = 0;
    if (body != null && !body.isObject()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "Return payload must be a JSON object");
    }
    if (body != null && body.has("damageFee")) {
      var value = body.get("damageFee");
      if (!value.isIntegralNumber() || !value.canConvertToInt() || value.intValue() < 0) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "damageFee must be a non-negative integer VND amount");
      }
      damageFee = value.longValue();
    }
    long lateDays = Math.max(0, ChronoUnit.DAYS.between(rental.getEndDate(), getToday()));
    long halfDays = Math.min(2, lateDays) + Math.max(0, lateDays - 2) * 2;
    long lateFee = Math.min(rental.getDeposit(), (halfDays * rental.getDevice().getDailyRate() + 1) / 2);
    long total = lateFee + damageFee;
    rental.setLateFee(checkedMoney(lateFee));
    rental.setDamageFee(checkedMoney(damageFee));
    rental.setRefundAmount(checkedMoney(Math.max(0, rental.getDeposit() - total)));
    rental.setExtraCharge(checkedMoney(Math.max(0, total - rental.getDeposit())));
    rental.setReturnedDate(getToday());
    rental.setStatus(RentalStatus.RETURNED);
    return rentalRepository.save(rental);
  }

  @Transactional(readOnly = true)
  public Map<String, Object> reportReturns(String rawFrom, String rawTo) {
    LocalDate from = parseStrictDate(rawFrom, "from");
    LocalDate to = parseStrictDate(rawTo, "to");
    if (from.isAfter(to)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "from must not be after to");
    }
    List<Rental> returned = rentalRepository.findAllByOrderByIdAsc().stream()
        .filter(r -> r.getStatus() == RentalStatus.RETURNED && r.getReturnedDate() != null)
        .filter(r -> !r.getReturnedDate().isBefore(from) && !r.getReturnedDate().isAfter(to)).toList();
    long lateCount = returned.stream().filter(r -> r.getReturnedDate().isAfter(r.getEndDate())).count();
    long revenue = returned.stream().mapToLong(r -> (long) r.getRentalFee() + r.getExtensionFee() + r.getLateFee() + r.getDamageFee()).sum();
    long lateRate = returned.isEmpty() ? 0 : Math.round(100.0 * lateCount / returned.size());
    return Map.of("from", from, "to", to, "returnedCount", returned.size(), "lateCount", lateCount, "lateRate", lateRate, "revenue", revenue);
  }
}
