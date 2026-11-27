package com.fastpay.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fastpay.entity.PayOrder;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 支付订单 Mapper 接口
 *
 * @author FastPay
 */
@Mapper
public interface PayOrderMapper extends BaseMapper<PayOrder> {

    // Keep disabled/deleted QR rows in this join: replacing a QR does not invalidate an issued order.
    // Closed orders reserve their original payment window because an old screenshot can still be paid.
    @Select("SELECT o.* FROM fp_pay_order o JOIN fp_pay_qrcode q ON q.id=o.qrcode_id " +
            "WHERE o.merchant_id=#{merchantId} AND q.merchant_id=#{merchantId} " +
            "AND q.channel_id=#{channelId} AND o.pay_type=#{payType} AND o.amount=#{amount} " +
            "AND o.status IN (0,3) AND o.expire_time > #{now} FOR UPDATE")
    List<PayOrder> selectChannelOrders(@Param("merchantId") Long merchantId,
                                      @Param("channelId") String channelId,
                                      @Param("payType") String payType,
                                      @Param("amount") BigDecimal amount,
                                      @Param("now") LocalDateTime now);

    /**
     * 统计今日订单数量
     */
    @Select("SELECT COUNT(*) FROM fp_pay_order WHERE DATE(create_time) = CURDATE()")
    Integer countTodayOrders();

    /**
     * 统计今日成功订单金额
     */
    @Select("SELECT IFNULL(SUM(pay_amount), 0) FROM fp_pay_order WHERE DATE(create_time) = CURDATE() AND status = 1")
    BigDecimal sumTodayAmount();

    /**
     * 统计今日成功订单数量
     */
    @Select("SELECT COUNT(*) FROM fp_pay_order WHERE DATE(create_time) = CURDATE() AND status = 1")
    Integer countTodaySuccessOrders();

    /**
     * 按商户统计订单
     */
    @Select("SELECT merchant_id, COUNT(*) as order_count, IFNULL(SUM(pay_amount), 0) as total_amount " +
            "FROM fp_pay_order WHERE status = 1 GROUP BY merchant_id")
    List<Map<String, Object>> statsByMerchant();

    /**
     * 按日期统计最近N天的订单
     */
    @Select("SELECT DATE(create_time) as date, COUNT(*) as order_count, " +
            "SUM(CASE WHEN status = 1 THEN 1 ELSE 0 END) as success_count, " +
            "IFNULL(SUM(CASE WHEN status = 1 THEN pay_amount ELSE 0 END), 0) as total_amount " +
            "FROM fp_pay_order WHERE create_time >= DATE_SUB(CURDATE(), INTERVAL #{days} DAY) " +
            "GROUP BY DATE(create_time) ORDER BY date DESC")
    List<Map<String, Object>> statsByDate(@Param("days") Integer days);
}
