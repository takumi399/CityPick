package com.citypick.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.citypick.domain.entity.AuditLog;
import com.citypick.domain.vo.AuditLogVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface AuditLogMapper extends BaseMapper<AuditLog> {
    List<AuditLogVO> selectAuditLogPage(@Param("offset") int offset, @Param("limit") int limit);
}
