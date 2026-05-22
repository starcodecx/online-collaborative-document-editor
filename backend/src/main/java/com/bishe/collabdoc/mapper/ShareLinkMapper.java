package com.bishe.collabdoc.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.bishe.collabdoc.entity.ShareLink;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface ShareLinkMapper extends BaseMapper<ShareLink> {
    @Select("select * from share_links where document_id = #{documentId} and enabled = 1 order by created_at desc limit 1")
    ShareLink findActiveByDocument(Long documentId);

    @Select("select * from share_links where token = #{token} and enabled = 1 limit 1")
    ShareLink findActiveByToken(String token);

    @Update("update share_links set enabled = 0 where document_id = #{documentId} and enabled = 1")
    int disableByDocument(Long documentId);
}
