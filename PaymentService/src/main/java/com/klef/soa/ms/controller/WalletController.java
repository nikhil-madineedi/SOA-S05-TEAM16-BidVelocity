package com.klef.soa.ms.controller;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.klef.soa.ms.dto.AuctionEntryRequest;
import com.klef.soa.ms.dto.AuctionEntryResponse;
import com.klef.soa.ms.dto.WalletDepositRequest;
import com.klef.soa.ms.dto.WalletResponse;
import com.klef.soa.ms.service.WalletService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@Validated
@RequestMapping("/wallet")
@RequiredArgsConstructor
@Tag(name = "Wallet & Escrow", description = "Wallet balance and 25% auction entry token APIs")
@SecurityRequirement(name = "bearerAuth")
public class WalletController {

    private final WalletService walletService;

    @Operation(summary = "Add funds to authenticated user wallet")
    @PreAuthorize("hasAnyRole('ADMIN','CUSTOMER')")
    @PostMapping("/deposit")
    public ResponseEntity<WalletResponse> deposit(@Valid @RequestBody WalletDepositRequest request) {
        return ResponseEntity.ok(walletService.deposit(request.getAmount()));
    }

    @Operation(summary = "Get authenticated user wallet balances and auction entry passes")
    @PreAuthorize("hasAnyRole('ADMIN','CUSTOMER')")
    @GetMapping("/my")
    public ResponseEntity<WalletResponse> getMyWallet() {
        return ResponseEntity.ok(walletService.getMyWallet());
    }

    @Operation(summary = "Ensure 25% refundable auction entry pass is locked for the auction")
    @PreAuthorize("hasAnyRole('ADMIN','CUSTOMER')")
    @PostMapping("/enter")
    public ResponseEntity<AuctionEntryResponse> enterAuction(@Valid @RequestBody AuctionEntryRequest request) {
        return ResponseEntity.ok(walletService.ensureAuctionEntryPass(request));
    }

    @Operation(summary = "Refund all active 25% entry deposits for an auction")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/refund/{auctionId}")
    public ResponseEntity<Map<String, Object>> refundAuctionDeposits(@PathVariable Long auctionId) {
        return ResponseEntity.ok(walletService.refundAuctionDeposits(auctionId));
    }
}
