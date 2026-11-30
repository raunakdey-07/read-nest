package com.readnest.payment;

import com.readnest.booking.BookingRepository;
import com.readnest.booking.SeatHoldRepository;
import com.readnest.common.ApiException;
import com.readnest.common.AuthUser;
import com.readnest.common.Role;
import com.readnest.library.LibraryRepository;
import com.readnest.notification.NotificationService;
import com.readnest.wallet.WalletService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Money is only added after Razorpay's signature checks out - and never twice. */
class PaymentServiceTest {

    private final RazorpayClient razorpay = mock(RazorpayClient.class);
    private final PaymentOrderRepository orders = mock(PaymentOrderRepository.class);
    private final WalletService wallet = mock(WalletService.class);
    private PaymentService service;
    private PaymentOrder order;
    private final AuthUser student = new AuthUser("student-1", Role.CONSUMER, "Riya", "riya@example.com");

    @BeforeEach
    void setUp() {
        service = new PaymentService(razorpay, orders, mock(BookingRepository.class), mock(LibraryRepository.class),
                mock(SeatHoldRepository.class), wallet, mock(NotificationService.class));
        order = new PaymentOrder();
        order.setRazorpayOrderId("order_1");
        order.setPurpose("WALLET");
        order.setConsumerId("student-1");
        order.setAmount(500);
        when(orders.findByRazorpayOrderId("order_1")).thenReturn(Optional.of(order));
    }

    @Test
    @DisplayName("TC-RZP-007 · Bad payment signature adds no money")
    void badSignatureAddsNoMoney() {
        when(razorpay.verifyPayment("order_1", "pay_1", "fake")).thenReturn(false);
        assertThrows(ApiException.class,
                () -> service.verify(student, new PaymentService.VerifyRequest("order_1", "pay_1", "fake")));
        verify(wallet, never()).credit(anyString(), anyInt(), anyString(), anyString(), any());
    }

    @Test
    @DisplayName("TC-RZP-008 · Good signature credits the wallet exactly once")
    void goodSignatureCreditsTheWalletExactlyOnce() {
        when(razorpay.verifyPayment("order_1", "pay_1", "sig")).thenReturn(true);
        service.verify(student, new PaymentService.VerifyRequest("order_1", "pay_1", "sig"));
        service.verify(student, new PaymentService.VerifyRequest("order_1", "pay_1", "sig"));   // browser retries
        verify(wallet, times(1)).credit(eq("student-1"), eq(500), eq("TOPUP"), anyString(), any());
        assertEquals("PAID", order.getStatus());
    }

    @Test
    @DisplayName("TC-RZP-015 · Someone else's payment order is not found")
    void someoneElsesOrderIsNotFound() {
        AuthUser other = new AuthUser("student-2", Role.CONSUMER, "Arjun", "arjun@example.com");
        assertThrows(ApiException.class,
                () -> service.verify(other, new PaymentService.VerifyRequest("order_1", "pay_1", "sig")));
    }
}
