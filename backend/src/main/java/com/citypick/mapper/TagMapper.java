package com.citypick.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.citypick.domain.entity.Tag;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface TagMapper extends BaseMapper<Tag> {
    @Update("UPDATE tags SET use_count = GREATEST(use_count + #{delta}, 0) WHERE id = #{id}")
    int incrementUseCount(@Param("id") Long id, @Param("delta") int delta);
}
