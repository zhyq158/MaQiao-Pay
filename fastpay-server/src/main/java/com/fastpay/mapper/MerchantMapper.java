package com.fastpay.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fastpay.entity.Merchant;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 商户 Mapper 接口
 *
 * @author FastPay
 */
@Mapper
public interface MerchantMapper extends BaseMapper<Merchant> {
    // Serialize order allocation across API instances using the existing merchant row.
    @Select("SELECT * FROM fp_merchant WHERE merchant_no=#{merchantNo} AND deleted=0 FOR UPDATE")
    Merchant lockByNo(@Param("merchantNo") String merchantNo);
}
