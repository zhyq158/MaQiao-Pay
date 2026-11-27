package com.fastpay.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Pattern;
import lombok.Data;
import java.math.BigDecimal;

/**
 * 收款二维码 DTO
 *
 * @author FastPay
 */
@Data
public class PayQrcodeDTO {

    /**
     * 二维码ID（更新时使用）
     */
    private Long id;

    /**
     * 所属店铺ID
     */
    @NotNull(message = "店铺ID不能为空")
    private Long shopId;

    /**
     * 通道ID
     */
    @NotNull(message = "通道ID不能为空")
    private Long channelId;

    /**
     * 支付类型：wxpay-微信，alipay-支付宝（冗余字段，由通道决定）
     */
    private String payType;

    /**
     * 二维码名称/备注
     */
    private String qrcodeName;

    /**
     * 二维码图片URL(前台解析出来的)
     */
    @NotBlank(message = "二维码内容不能为空")
    private String qrcodeUrl;

    @NotNull(message = "二维码类型不能为空")
    @Pattern(regexp = "NORMAL|FIXED", message = "二维码类型无效")
    private String qrcodeType = "NORMAL";

    private BigDecimal fixedAmount;

    @AssertTrue(message = "普通码不能设置金额；固定码金额须为0.01至99999999.99元，最多两位小数")
    public boolean isAmountConfigurationValid() {
        if ("NORMAL".equals(qrcodeType)) return fixedAmount == null;
        return "FIXED".equals(qrcodeType) && fixedAmount != null
                && fixedAmount.signum() > 0 && fixedAmount.scale() <= 2
                && fixedAmount.compareTo(new BigDecimal("99999999.99")) <= 0;
    }

    /**
     * 排序权重
     */
    private Integer sortWeight;
}
