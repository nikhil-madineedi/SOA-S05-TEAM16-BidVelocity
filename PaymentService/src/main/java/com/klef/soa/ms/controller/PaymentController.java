package com.klef.soa.ms.controller;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import com.klef.soa.ms.entity.Payment;
import com.klef.soa.ms.service.PaymentService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@Validated
@RequestMapping({"/payments", "/payment"})
@RequiredArgsConstructor
@Tag(name = "Payment Service", description = "CRUD APIs for auction winner payments")
@SecurityRequirement(name = "bearerAuth")
public class PaymentController {

    private final PaymentService paymentService;

    @Operation(summary = "Create a payment")
    @PreAuthorize("hasAnyRole('ADMIN','CUSTOMER')")
    @PostMapping
    public ResponseEntity<Payment> addPayment(@Valid @RequestBody Payment payment) {
        return new ResponseEntity<>(paymentService.addPayment(payment), HttpStatus.CREATED);
    }

    @Operation(summary = "Get payment by ID")
    @PreAuthorize("hasAnyRole('ADMIN','CUSTOMER')")
    @GetMapping("/{paymentId}")
    public ResponseEntity<Payment> getPaymentById(@PathVariable Long paymentId) {
        return ResponseEntity.ok(paymentService.getPaymentById(paymentId));
    }

    @Operation(summary = "Get all payments")
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping
    public ResponseEntity<List<Payment>> getAllPayments() {
        return ResponseEntity.ok(paymentService.getAllPayments());
    }

    @Operation(summary = "Get payments by auction ID")
    @PreAuthorize("hasAnyRole('ADMIN','CUSTOMER')")
    @GetMapping("/auction/{auctionId}")
    public ResponseEntity<List<Payment>> getPaymentsByAuctionId(@PathVariable Long auctionId) {
        return ResponseEntity.ok(paymentService.getPaymentsByAuctionId(auctionId));
    }

    @Operation(summary = "Get payments by winner ID")
    @PreAuthorize("hasAnyRole('ADMIN','CUSTOMER')")
    @GetMapping("/winner/{winnerId}")
    public ResponseEntity<List<Payment>> getPaymentsByWinnerId(@PathVariable Long winnerId) {
        return ResponseEntity.ok(paymentService.getPaymentsByWinnerId(winnerId));
    }

    @Operation(summary = "Verify if authenticated user is the highest bidder eligible to pay")
    @PreAuthorize("hasAnyRole('ADMIN','CUSTOMER')")
    @GetMapping("/verify-winner/{auctionId}")
    public ResponseEntity<Map<String, Object>> verifyWinnerEligibility(@PathVariable Long auctionId) {
        return ResponseEntity.ok(paymentService.verifyWinnerEligibility(auctionId));
    }

    @Operation(summary = "Update a payment")
    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{paymentId}")
    public ResponseEntity<Payment> updatePayment(
            @PathVariable Long paymentId,
            @Valid @RequestBody Payment payment) {
        return ResponseEntity.ok(paymentService.updatePayment(paymentId, payment));
    }

    @Operation(summary = "Delete a payment")
    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{paymentId}")
    public ResponseEntity<String> deletePayment(@PathVariable Long paymentId) {
        paymentService.deletePayment(paymentId);
        return ResponseEntity.ok("Payment deleted successfully");
    }
}
