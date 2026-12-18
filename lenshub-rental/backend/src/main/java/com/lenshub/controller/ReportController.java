package com.lenshub.controller;

import com.lenshub.service.RentalService;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/reports")
public class ReportController {
  private final RentalService rentalService;
  public ReportController(RentalService rentalService) { this.rentalService = rentalService; }

  @GetMapping("/returns")
  public Map<String, Object> reportReturns(@RequestParam(required = false) String from,
      @RequestParam(required = false) String to) {
    return rentalService.reportReturns(from, to);
  }
}
