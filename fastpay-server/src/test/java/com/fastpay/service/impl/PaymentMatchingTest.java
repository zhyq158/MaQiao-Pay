package com.fastpay.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.fastpay.common.BusinessException;
import com.fastpay.dto.BizCallbackDTO;
import com.fastpay.dto.CreateOrderDTO;
import com.fastpay.dto.PayNotifyDTO;
import com.fastpay.entity.*;
import com.fastpay.mapper.*;
import com.fastpay.service.PayOrderService;
import com.fastpay.service.PayQrcodeService;
import com.fastpay.util.SignUtil;
import com.fastpay.websocket.PayResultWebSocket;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.concurrent.Executor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PaymentMatchingTest {
    private final List<PayOrder> candidates = new ArrayList<>();
    private PayOrderMapper orders;
    private MerchantMapper merchants;
    private ShopMapper shops;
    private PayQrcodeMapper codes;
    private PayQrcodeService qrService;
    private PayOrderService confirmer;
    private PayOrderServiceImpl creator;
    private PayNotifyServiceImpl notifier;
    private Merchant merchant;
    private PayQrcode code;
    private BizCallbackDTO notification;

    @BeforeEach
    void setup() {
        var assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "payment-test");
        for (Class<?> type : List.of(PayOrder.class, Merchant.class, Shop.class, PayQrcode.class)) {
            TableInfoHelper.initTableInfo(assistant, type);
        }
        orders = mock(PayOrderMapper.class, invocation -> {
            String name = invocation.getMethod().getName();
            if (name.equals("selectList") || name.equals("selectChannelOrders")) return candidates;
            return RETURNS_DEFAULTS.answer(invocation);
        });
        merchant = new Merchant();
        merchant.setId(7L);
        merchant.setMerchantNo("M_TEST");
        merchant.setStatus(1);
        merchant.setApiSecret("local-test-only");
        merchants = mock(MerchantMapper.class, invocation -> {
            if (List.of("selectOne", "lockByNo", "selectById").contains(invocation.getMethod().getName())) return merchant;
            return RETURNS_DEFAULTS.answer(invocation);
        });
        shops = mock(ShopMapper.class);
        codes = mock(PayQrcodeMapper.class);
        qrService = mock(PayQrcodeService.class);
        confirmer = mock(PayOrderService.class);
        Executor inline = Runnable::run;
        creator = spy(new PayOrderServiceImpl(merchants, shops, codes, qrService, inline));
        ReflectionTestUtils.setField(creator, "baseMapper", orders);
        ReflectionTestUtils.setField(creator, "orderTimeoutMinutes", 10);
        doReturn(0L).when(creator).count(any());
        doReturn(true).when(creator).save(any());
        code = new PayQrcode();
        code.setId(4L);
        code.setShopId(12L);
        code.setMerchantId(7L);
        code.setChannelId("1");
        code.setPayType("wxpay");
        code.setFixedAmount(new BigDecimal("1.00"));
        when(qrService.getAvailableQrcode(any(), any(), any(), any())).thenReturn(code);
        Shop shop = new Shop();
        shop.setId(12L);
        shop.setShopNo("SHOP_TEST");
        when(shops.selectById(12L)).thenReturn(shop);
        notifier = new PayNotifyServiceImpl(orders, codes, confirmer, merchants,
                mock(MerchantChannelMapper.class), shops, inline);
        ReflectionTestUtils.setField(notifier, "orderTimeoutMinutes", 10);
        MerchantChannel channel = new MerchantChannel();
        channel.setId(1L);
        channel.setMerchantId(7L);
        channel.setPayType("wxpay");
        PayNotifyDTO dto = new PayNotifyDTO();
        dto.setMsg("微信支付 | 个人收款码到账¥1.00");
        dto.setReceiveTime(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        notification = new BizCallbackDTO();
        notification.setPayNotifyDTO(dto);
        notification.setMerchantChannel(channel);
    }

    private PayOrder pending(String orderNo) {
        PayOrder order = new PayOrder();
        order.setId((long) orderNo.hashCode());
        order.setOrderNo(orderNo);
        order.setOutTradeNo("OUT_" + orderNo);
        order.setMerchantId(7L);
        order.setQrcodeId(4L);
        order.setAmount(new BigDecimal("1.00"));
        order.setStatus(0);
        order.setCreateTime(LocalDateTime.now().minusMinutes(1));
        order.setExpireTime(LocalDateTime.now().plusMinutes(9));
        return order;
    }

    private CreateOrderDTO request() {
        CreateOrderDTO dto = new CreateOrderDTO();
        dto.setMerchantNo("M_TEST");
        dto.setOutTradeNo("NEW_ORDER");
        dto.setShopNo("SHOP_TEST");
        dto.setPayType("wxpay");
        dto.setAmount(new BigDecimal("1.00"));
        dto.setSubject("test");
        dto.setTimestamp(System.currentTimeMillis() / 1000);
        var params = new TreeMap<String, Object>();
        params.put("merchantNo", dto.getMerchantNo());
        params.put("outTradeNo", dto.getOutTradeNo());
        params.put("shopNo", dto.getShopNo());
        params.put("payType", dto.getPayType());
        params.put("amount", dto.getAmount().toPlainString());
        params.put("subject", dto.getSubject());
        params.put("timestamp", dto.getTimestamp().toString());
        dto.setSign(SignUtil.generateSign(params, merchant.getApiSecret()));
        return dto;
    }

    @Test
    void refusesSecondSameAmountEvenIfOldQrWasReplaced() {
        PayOrder old = pending("OLD");
        old.setQrcodeId(3L);
        candidates.add(old);
        var error = assertThrows(BusinessException.class, () -> creator.createOrder(request(), "127.0.0.1"));
        assertTrue(error.getMessage().contains("同金额"));
        verify(creator, never()).save(any());
    }

    @Test
    void closedButUnexpiredQrCannotBeImmediatelyReassigned() {
        PayOrder old = pending("CLOSED");
        old.setStatus(3);
        candidates.add(old);
        assertThrows(BusinessException.class, () -> creator.createOrder(request(), "127.0.0.1"));
    }

    @Test
    void freeChannelCreatesExactAmountOrder() {
        assertEquals(new BigDecimal("1.00"), creator.createOrder(request(), "127.0.0.1").getAmount());
        verify(creator).save(any());
    }

    @Test
    void multipleLegacyCandidatesNeverSelectOldestOrNewest() {
        candidates.add(pending("OLD"));
        candidates.add(pending("NEW"));
        assertFalse(notifier.handleWxPayNotify(notification));
        verifyNoInteractions(confirmer);
    }

    @Test
    void closedCandidateIsNotAutomaticallyPaid() {
        var closed = pending("CLOSED");
        closed.setStatus(3);
        candidates.add(closed);
        assertFalse(notifier.handleWxPayNotify(notification));
        verifyNoInteractions(confirmer);
    }

    @Test
    void missingNotificationTimeDoesNotGuessAnOrder() {
        candidates.add(pending("ONE"));
        notification.getPayNotifyDTO().setReceiveTime("invalid");
        assertFalse(notifier.handleWxPayNotify(notification));
        verifyNoInteractions(confirmer);
    }

    @Test
    void uniqueCandidateConfirmsBeforeSuccessPush() {
        candidates.add(pending("ONE"));
        try (var ws = mockStatic(PayResultWebSocket.class)) {
            ws.when(() -> PayResultWebSocket.hasActiveConnection(anyString())).thenReturn(true);
            doAnswer(invocation -> {
                ws.verifyNoInteractions();
                return null;
            }).when(confirmer).confirmPay("ONE", 7L);
            assertTrue(notifier.handleWxPayNotify(notification));
            ws.verify(() -> PayResultWebSocket.sendPaySuccess("OUT_ONE", "ONE", "1.00"));
        }
    }

    @Test
    void failedConfirmationNeverPushesSuccess() {
        candidates.add(pending("ONE"));
        doThrow(new BusinessException("commit failed")).when(confirmer).confirmPay("ONE", 7L);
        try (var ws = mockStatic(PayResultWebSocket.class)) {
            ws.when(() -> PayResultWebSocket.hasActiveConnection(anyString())).thenReturn(true);
            assertFalse(notifier.handleWxPayNotify(notification));
            ws.verifyNoInteractions();
        }
    }

    @Test
    void notificationBeforeOrderNeverMatches() {
        PayOrder future = pending("FUTURE");
        future.setCreateTime(LocalDateTime.now().plusSeconds(5));
        candidates.add(future);
        assertFalse(notifier.handleWxPayNotify(notification));
        verifyNoInteractions(confirmer);
    }

    @Test
    void concurrentConfirmationThatLosesStateUpdateNeverUpdatesStatistics() {
        PayOrder order = pending("RACE");
        doReturn(order).when(creator).queryOrder("RACE");
        doReturn(false).when(creator).update(any(PayOrder.class), any());
        assertThrows(BusinessException.class, () -> creator.confirmPay("RACE", 7L));
        verify(codes, never()).updateById(any());
        verify(shops, never()).updateById(any());
    }

    @Test
    void expirationCannotOverwriteAConcurrentPayment() {
        PayOrder stale = pending("EXPIRED");
        stale.setExpireTime(LocalDateTime.now().minusSeconds(1));
        PayOrder paid = pending("EXPIRED");
        paid.setStatus(1);
        doReturn(stale, paid).when(creator).queryOrder("EXPIRED");
        doReturn(false).when(creator).update(any(PayOrder.class), any());
        assertEquals(1, creator.getPayPageData("EXPIRED").getStatus());
        verify(creator, never()).updateById(any());
    }

    @Test
    void closeCannotOverwriteAConcurrentPayment() {
        doReturn(pending("CLOSE_RACE")).when(creator).queryOrder("CLOSE_RACE");
        doReturn(false).when(creator).update(any(PayOrder.class), any());
        assertThrows(BusinessException.class, () -> creator.closeOrder("CLOSE_RACE", 7L));
        verify(creator, never()).updateById(any());
    }
}
