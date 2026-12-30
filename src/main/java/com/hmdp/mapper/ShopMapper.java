package com.hmdp.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hmdp.entity.Shop;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

public interface ShopMapper extends BaseMapper<Shop> {

    @Select("""
            SELECT s.type_id AS typeId, COALESCE(t.name, '其他') AS name, COUNT(*) AS value
            FROM tb_shop s
            LEFT JOIN tb_shop_type t ON s.type_id = t.id
            WHERE s.type_id IS NOT NULL
            GROUP BY s.type_id, t.name
            ORDER BY value DESC
            """)
    List<Map<String, Object>> selectShopTypeDistribution();
}
