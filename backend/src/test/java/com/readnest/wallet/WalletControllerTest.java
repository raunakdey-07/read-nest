package com.readnest.wallet;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.readnest.common.ApiException;
import com.readnest.common.AuthUser;
import com.readnest.common.Role;
import com.readnest.payment.RazorpayClient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/** Wallet top-up rule when Razorpay is switched on. No database needed. */
class WalletControllerTest {

    private final AuthUser student = new AuthUser("s1", Role.CONSUMER, "Riya", "riya@example.com");

    @Test
    @DisplayName("TC-WAL-004 · With Razorpay keys set, a direct top-up is refused (money must come through Razorpay)")
    void directTopUpRefused() {
        WalletService wallet = mock(WalletService.class);
        RazorpayClient razorpay = new RazorpayClient("rzp_test_example", "secret", "", new ObjectMapper());
        WalletController c = new WalletController(wallet, razorpay);
        ApiException e = assertThrows(ApiException.class, () -> c.topUp(student, Map.of("amount", 500)));
        assertTrue(e.getMessage().contains("Use Razorpay to add money"), e.getMessage());
        verify(wallet, never()).topUp(anyString(), anyInt());
    }

    @Test
    @DisplayName("TC-WAL-002 · Without Razorpay keys, a direct top-up goes to the wallet")
    void directTopUpWithoutRazorpay() {
        WalletService wallet = mock(WalletService.class);
        WalletController c = new WalletController(wallet, new RazorpayClient("", "", "", new ObjectMapper()));
        c.topUp(student, Map.of("amount", 500));
        verify(wallet).topUp("s1", 500);
    }
}
