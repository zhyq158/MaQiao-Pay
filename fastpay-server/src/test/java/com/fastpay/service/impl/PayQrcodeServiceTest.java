package com.fastpay.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.fastpay.common.BusinessException;
import com.fastpay.dto.PayQrcodeDTO;
import com.fastpay.entity.PayQrcode;
import com.fastpay.entity.MerchantChannel;
import com.fastpay.entity.Shop;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fastpay.mapper.MerchantChannelMapper;
import com.fastpay.mapper.PayQrcodeMapper;
import com.fastpay.mapper.ShopMapper;
import jakarta.validation.Validation;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class PayQrcodeServiceTest {
    private PayQrcodeServiceImpl service;
    private ShopMapper shops;
    private MerchantChannelMapper channels;
    private final List<LambdaQueryWrapper<PayQrcode>> queries = new ArrayList<>();
    private final List<PayQrcode> answers = new ArrayList<>();

    @BeforeEach
    void setup() {
        var assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "test");
        TableInfoHelper.initTableInfo(assistant, Shop.class);
        TableInfoHelper.initTableInfo(assistant, PayQrcode.class);
        shops = mock(ShopMapper.class);
        channels = mock(MerchantChannelMapper.class);
        service = spy(new PayQrcodeServiceImpl(shops, channels));
        var mapper = mock(PayQrcodeMapper.class);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);
        Shop shop = new Shop();
        shop.setId(12L);
        shop.setMerchantId(7L);
        when(shops.selectOne(any())).thenReturn(shop);
        doAnswer(invocation -> {
            LambdaQueryWrapper<PayQrcode> query = invocation.getArgument(0);
            query.getSqlSegment();
            queries.add(query);
            return answers.size() >= queries.size() ? answers.get(queries.size() - 1) : null;
        }).when(service).getOne(any(Wrapper.class));
    }

    @Test
    void exactFixedAmountIsPreferredAndScoped() {
        PayQrcode fixed = new PayQrcode();
        fixed.setFixedAmount(new BigDecimal("1.20"));
        answers.add(fixed);
        assertSame(fixed, service.getAvailableQrcode(7L, "shop", "wxpay", new BigDecimal("1.20")));
        assertEquals(1, queries.size());
        String sql = queries.get(0).getSqlSegment();
        assertTrue(sql.contains("fixed_amount ="));
        assertTrue(sql.contains("merchant_id ="));
        assertTrue(sql.contains("shop_id ="));
        assertTrue(sql.contains("pay_type ="));
        assertTrue(sql.contains("status ="));
        assertTrue(sql.contains("LIMIT 1"));
        assertTrue(queries.get(0).getParamNameValuePairs().containsValue(new BigDecimal("1.20")));
        assertTrue(queries.get(0).getParamNameValuePairs().containsValue(7L));
        assertTrue(queries.get(0).getParamNameValuePairs().containsValue(12L));
        assertTrue(queries.get(0).getParamNameValuePairs().containsValue("wxpay"));
    }

    @Test
    void fallbackOnlyUsesNormalCodes() {
        answers.add(null);
        PayQrcode normal = new PayQrcode();
        answers.add(normal);
        assertSame(normal, service.getAvailableQrcode(7L, "shop", "alipay", new BigDecimal("2.00")));
        assertEquals(2, queries.size());
        assertTrue(queries.get(1).getSqlSegment().contains("fixed_amount IS NULL"));
        assertTrue(queries.get(1).getParamNameValuePairs().containsValue("alipay"));
    }

    @Test
    void noMatchingFixedOrNormalCodeReturnsNone() {
        assertNull(service.getAvailableQrcode(7L, "shop", "wxpay", new BigDecimal("2.00")));
        assertEquals(2, queries.size());
    }

    @Test
    void foreignShopCannotBeUsed() {
        Shop foreign = new Shop();
        foreign.setMerchantId(99L);
        when(shops.selectOne(any())).thenReturn(foreign);
        assertThrows(BusinessException.class, () -> service.getAvailableQrcode(7L, "shop", "wxpay", BigDecimal.ONE));
        assertTrue(queries.isEmpty());
    }

    @Test
    void unknownShopIsRejected() {
        when(shops.selectOne(any())).thenReturn(null);
        assertThrows(BusinessException.class, () -> service.getAvailableQrcode(7L, "missing", "wxpay", BigDecimal.ONE));
    }

    @Test
    void amountAndPayTypeMustBeValid() {
        for (BigDecimal amount : new BigDecimal[]{null, BigDecimal.ZERO, new BigDecimal("-1"), new BigDecimal("0.001")}) {
            assertThrows(BusinessException.class, () -> service.getAvailableQrcode(7L, "shop", "wxpay", amount));
        }
        assertThrows(BusinessException.class, () -> service.getAvailableQrcode(7L, "shop", "", BigDecimal.ONE));
    }

    @Test
    void uploadConfigurationValidation() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            PayQrcodeDTO dto = new PayQrcodeDTO();
            dto.setShopId(12L);
            dto.setChannelId(1L);
            dto.setQrcodeUrl("wxp://test");
            assertTrue(validator.validate(dto).isEmpty()); // Old callers remain normal.
            dto.setQrcodeType("FIXED");
            assertFalse(validator.validate(dto).isEmpty());
            for (String amount : new String[]{"0", "-1", "0.001", "100000000.00"}) {
                dto.setFixedAmount(new BigDecimal(amount));
                assertFalse(validator.validate(dto).isEmpty(), amount);
            }
            dto.setFixedAmount(new BigDecimal("0.01"));
            assertTrue(validator.validate(dto).isEmpty());
            dto.setQrcodeType("NORMAL");
            assertFalse(validator.validate(dto).isEmpty());
            dto.setFixedAmount(null);
            dto.setQrcodeType("INVALID");
            assertFalse(validator.validate(dto).isEmpty());
            dto.setQrcodeType("NORMAL");
            dto.setQrcodeUrl(" ");
            assertFalse(validator.validate(dto).isEmpty());
        }
    }

    @Test
    void editingCannotChangeFixedAmount() {
        PayQrcode existing = new PayQrcode();
        existing.setId(1L);
        existing.setMerchantId(7L);
        existing.setFixedAmount(new BigDecimal("1.00"));
        doReturn(existing).when(service).getById(1L);
        PayQrcodeDTO dto = new PayQrcodeDTO();
        dto.setId(1L);
        dto.setQrcodeType("FIXED");
        dto.setFixedAmount(new BigDecimal("2.00"));
        assertThrows(BusinessException.class, () -> service.updateQrcode(dto, 7L));
        verify(service, never()).updateById(any());
    }

    @Test
    void uploadPersistsFixedOrNormalAmount() {
        Shop shop = new Shop();
        shop.setMerchantId(7L);
        when(shops.selectById(12L)).thenReturn(shop);
        MerchantChannel channel = new MerchantChannel();
        channel.setMerchantId(7L);
        channel.setStatus(1);
        channel.setPayType("wxpay");
        when(channels.selectById(1L)).thenReturn(channel);
        doReturn(true).when(service).save(any());
        PayQrcodeDTO dto = new PayQrcodeDTO();
        dto.setShopId(12L);
        dto.setChannelId(1L);
        dto.setQrcodeUrl("wxp://fixture");
        assertNull(service.addQrcode(dto, 7L).getFixedAmount());
        dto.setQrcodeType("FIXED");
        dto.setFixedAmount(new BigDecimal("0.01"));
        assertEquals(new BigDecimal("0.01"), service.addQrcode(dto, 7L).getFixedAmount());
        dto.setFixedAmount(null);
        assertThrows(BusinessException.class, () -> service.addQrcode(dto, 7L));
    }

    @Test
    void editingSameAmountIsAllowedButChangingTypeIsNot() {
        PayQrcode existing = new PayQrcode();
        existing.setId(1L);
        existing.setMerchantId(7L);
        existing.setFixedAmount(new BigDecimal("1.00"));
        doReturn(existing).when(service).getById(1L);
        doReturn(true).when(service).updateById(any());
        PayQrcodeDTO dto = new PayQrcodeDTO();
        dto.setId(1L);
        dto.setQrcodeType("FIXED");
        dto.setFixedAmount(new BigDecimal("1.0"));
        dto.setQrcodeName("updated");
        assertDoesNotThrow(() -> service.updateQrcode(dto, 7L));
        assertEquals("updated", existing.getQrcodeName());
        dto.setQrcodeType("NORMAL");
        dto.setFixedAmount(null);
        assertThrows(BusinessException.class, () -> service.updateQrcode(dto, 7L));
    }

    @Test
    void listSeparatesBothTypesInDatabaseBeforePagination() {
        Page<PayQrcode> page = new Page<>();
        List<String> sqls = new ArrayList<>();
        doAnswer(invocation -> {
            LambdaQueryWrapper<PayQrcode> query = invocation.getArgument(1);
            sqls.add(query.getSqlSegment());
            return page;
        }).when(service).page(any(Page.class), any(Wrapper.class));
        service.pageQrcodes(page, 7L, 12L, "wxpay", "NORMAL");
        service.pageQrcodes(page, 7L, 12L, "wxpay", "FIXED");
        service.pageQrcodes(page, 7L, 12L, "wxpay", null);
        assertTrue(sqls.get(0).contains("fixed_amount IS NULL"));
        assertTrue(sqls.get(1).contains("fixed_amount IS NOT NULL"));
        assertFalse(sqls.get(2).contains("fixed_amount"));
        assertThrows(BusinessException.class, () -> service.pageQrcodes(page, 7L, 12L, "wxpay", "INVALID"));
    }
}
