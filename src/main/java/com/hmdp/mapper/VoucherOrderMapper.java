package com.hmdp.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hmdp.entity.VoucherOrder;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public interface VoucherOrderMapper extends BaseMapper<VoucherOrder> {

    @Select("""
            SELECT
                COUNT(*) AS totalOrders,
                COALESCE(SUM(CASE WHEN o.create_time >= #{startOfToday} THEN 1 ELSE 0 END), 0) AS todayOrders,
                COALESCE(SUM(CASE WHEN o.status NOT IN (4, 6) THEN COALESCE(v.pay_value, 0) ELSE 0 END), 0) AS totalSalesFen,
                COALESCE(SUM(CASE WHEN o.create_time >= #{startOfToday} AND o.status NOT IN (4, 6)
                    THEN COALESCE(v.pay_value, 0) ELSE 0 END), 0) AS todaySalesFen
            FROM tb_voucher_order o
            LEFT JOIN tb_voucher v ON o.voucher_id = v.id
            """)
    Map<String, Object> selectOrderSalesOverview(@Param("startOfToday") LocalDateTime startOfToday);

    @Select("""
            SELECT
                DATE_FORMAT(o.create_time, '%Y-%m-%d') AS day,
                COUNT(*) AS orders,
                COALESCE(SUM(CASE WHEN o.status NOT IN (4, 6) THEN COALESCE(v.pay_value, 0) ELSE 0 END), 0) AS salesFen
            FROM tb_voucher_order o
            LEFT JOIN tb_voucher v ON o.voucher_id = v.id
            WHERE o.create_time >= #{start}
            GROUP BY DATE_FORMAT(o.create_time, '%Y-%m-%d')
            """)
    List<Map<String, Object>> selectDailyOrderTrend(@Param("start") LocalDateTime start);
}
