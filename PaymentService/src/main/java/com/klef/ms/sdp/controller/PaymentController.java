package com.klef.ms.sdp.controller;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.klef.ms.sdp.dto.PaymentRequest;
import com.klef.ms.sdp.dto.PaymentResponse;
import com.klef.ms.sdp.service.PaymentService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/payment")
public class PaymentController
{
    @Autowired
    private PaymentService service;

    @GetMapping("/test")
    public String test()
    {
        return "Payment Service Controller is Working";
    }

    @PostMapping("/add")
    public ResponseEntity<PaymentResponse> addPayment(@Valid @RequestBody PaymentRequest request)
    {
        return new ResponseEntity<>(service.addPayment(request), HttpStatus.CREATED);
    }

    @PostMapping("/createfrombid/{auctionId}")
    public ResponseEntity<PaymentResponse> createFromHighestBid(@PathVariable Long auctionId)
    {
        return new ResponseEntity<>(service.createPaymentFromHighestBid(auctionId), HttpStatus.CREATED);
    }

    @GetMapping("/display/{id}")
    public ResponseEntity<PaymentResponse> getPaymentById(@PathVariable Long id)
    {
        return ResponseEntity.ok(service.getPaymentById(id));
    }

    @GetMapping("/displayall")
    public ResponseEntity<List<PaymentResponse>> getAllPayments()
    {
        return ResponseEntity.ok(service.getAllPayments());
    }

    @GetMapping("/displaybyuser/{userId}")
    public ResponseEntity<List<PaymentResponse>> getPaymentsByUser(@PathVariable Long userId)
    {
        return ResponseEntity.ok(service.getPaymentsByUser(userId));
    }

    @GetMapping("/displaybyauction/{auctionId}")
    public ResponseEntity<List<PaymentResponse>> getPaymentsByAuction(@PathVariable Long auctionId)
    {
        return ResponseEntity.ok(service.getPaymentsByAuction(auctionId));
    }

    @PutMapping("/status/{id}")
    public ResponseEntity<PaymentResponse> updateStatus(@PathVariable Long id, @RequestParam String status)
    {
        return ResponseEntity.ok(service.updatePaymentStatus(id, status));
    }

    @DeleteMapping("/delete/{id}")
    public ResponseEntity<String> deletePayment(@PathVariable Long id)
    {
        service.deletePayment(id);
        return ResponseEntity.ok("Payment deleted successfully.");
    }
}
