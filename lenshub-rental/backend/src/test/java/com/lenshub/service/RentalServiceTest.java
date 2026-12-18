package com.lenshub.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.lenshub.dto.CreateRentalRequest;
import com.lenshub.exception.ApiException;
import com.lenshub.model.*;
import com.lenshub.repository.*;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RentalServiceTest {
  RentalRepository rentals = mock(RentalRepository.class);
  DeviceRepository devices = mock(DeviceRepository.class);
  ExtensionLogRepository logs = mock(ExtensionLogRepository.class);
  RentalService service = new RentalService(rentals, devices, logs, "2026-12-21");
  Rental rental;
  @BeforeEach void setup() {
    Device device = new Device(); device.setId(31L); device.setDailyRate(300001);
    rental = new Rental(); rental.setId(81L); rental.setDevice(device);
    rental.setStartDate(LocalDate.parse("2026-12-20")); rental.setEndDate(LocalDate.parse("2026-12-23"));
    when(rentals.findDeviceId(81L)).thenReturn(Optional.of(31L));
    when(devices.findLockedById(31L)).thenReturn(Optional.of(device));
    when(rentals.findLockedById(81L)).thenReturn(Optional.of(rental));
    when(rentals.findByDeviceIdAndStatusIn(eq(31L), anyList())).thenReturn(List.of(rental));
    when(logs.findByRentalIdOrderByIdAsc(81L)).thenReturn(List.of());
  }
  @Test void tieredFeeRoundsTotalAndStoresHistory() {
    var result = service.extendRental(81L, "2026-12-28");
    assertEquals(1380005, result.get("fee"));
    assertEquals(1, rental.getExtensionCount());
    verify(logs).save(argThat(log -> log.getAddedDays() == 5 && log.getFee() == 1380005));
  }
  @Test void bookingStartingOnNewEndDateBlocksExtension() {
    Rental other = new Rental(); other.setId(82L);
    other.setStartDate(LocalDate.parse("2026-12-28")); other.setEndDate(LocalDate.parse("2026-12-30"));
    when(rentals.findByDeviceIdAndStatusIn(eq(31L), anyList())).thenReturn(List.of(rental, other));
    assertEquals(409, assertThrows(ApiException.class, () -> service.extendRental(81L, "2026-12-28")).getStatus().value());
    verify(logs, never()).save(any());
  }
  @Test void thirdExtensionIsRejected() {
    rental.setExtensionCount(2);
    assertThrows(ApiException.class, () -> service.extendRental(81L, "2026-12-24"));
  }
  @Test void invalidCalendarDateIsRejected() {
    assertEquals(400, assertThrows(ApiException.class, () -> service.parseStrictDate("2026-02-29", "date")).getStatus().value());
  }

  @Test void oversizedCustomerNameIsRejectedBeforeDatabaseWrite() {
    CreateRentalRequest request = new CreateRentalRequest();
    request.setCustomerName("A".repeat(101));

    ApiException error = assertThrows(ApiException.class, () -> service.createRental(request));

    assertEquals(400, error.getStatus().value());
    verifyNoInteractions(devices);
    verify(rentals, never()).save(any());
  }

  @Test void oneLateDayRoundsHalfRateAndRefundsDeposit() {
    rental.setStatus(RentalStatus.PICKED_UP); rental.setDeposit(1000000);
    rental.setEndDate(LocalDate.parse("2026-12-20"));
    service.returnRental(81L, null);
    assertEquals(150001, rental.getLateFee());
    assertEquals(849999, rental.getRefundAmount());
    assertEquals(RentalStatus.RETURNED, rental.getStatus());
  }
  @Test void threeLateDaysUseFullRateAfterFirstTwo() {
    rental.setStatus(RentalStatus.PICKED_UP); rental.setDeposit(1000000);
    rental.setEndDate(LocalDate.parse("2026-12-18"));
    service.returnRental(81L, null);
    assertEquals(600002, rental.getLateFee());
    assertEquals(399998, rental.getRefundAmount());
  }
  @Test void extensionMoneyOverflowReturnsBadRequestBeforeWritingHistory() {
    rental.getDevice().setDailyRate(Integer.MAX_VALUE);
    assertEquals(400, assertThrows(ApiException.class, () -> service.extendRental(81L, "2026-12-25")).getStatus().value());
    verify(logs, never()).save(any());
  }
  @Test void depositSettlementSupportsMaxIntegerDamageWithoutOverflow() throws Exception {
    rental.setStatus(RentalStatus.PICKED_UP); rental.setDeposit(1000000);
    rental.setEndDate(LocalDate.parse("2026-12-19"));
    var body = new com.fasterxml.jackson.databind.ObjectMapper().readTree("{\"damageFee\":2147483647}");
    service.returnRental(81L, body);
    assertEquals(2146783648, rental.getExtraCharge());
    assertEquals(0, rental.getRefundAmount());
  }
}
