package com.bishe.collabdoc.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.bishe.collabdoc.entity.Document;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface DocumentMapper extends BaseMapper<Document> {
    @Select("""
        select d.*, u.nickname owner_name
        from documents d
        join users u on u.id = d.owner_id
        left join permissions p on p.document_id = d.id and p.user_id = #{userId}
        where d.deleted = 0 and (d.owner_id = #{userId} or d.visibility = 'PUBLIC' or p.id is not null)
        order by d.updated_at desc
        """)
    List<Map<String, Object>> visibleDocuments(Long userId);

    @Select("select * from documents where collab_doc_id = #{collabDocId} and deleted = 0 limit 1")
    Document findByCollabDocId(String collabDocId);

    @Select("select count(*) from documents where deleted = 0")
    long activeCount();
}
