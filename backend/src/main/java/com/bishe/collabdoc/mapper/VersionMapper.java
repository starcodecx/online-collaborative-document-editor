package com.bishe.collabdoc.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.bishe.collabdoc.entity.VersionRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface VersionMapper extends BaseMapper<VersionRecord> {
    @Select("select coalesce(max(version_no), 0) from versions where document_id = #{documentId}")
    int maxVersionNo(Long documentId);
}
