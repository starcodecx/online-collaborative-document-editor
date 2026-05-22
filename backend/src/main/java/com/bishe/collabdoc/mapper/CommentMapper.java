package com.bishe.collabdoc.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.bishe.collabdoc.entity.CommentRecord;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface CommentMapper extends BaseMapper<CommentRecord> {
    @Select("""
        select c.*, u.nickname, u.username
        from comments c join users u on u.id = c.user_id
        where c.document_id = #{documentId}
        order by coalesce(c.parent_id, c.id), c.created_at
        """)
    List<Map<String, Object>> listByDocument(Long documentId);

    @Select("""
        select c.*, u.nickname, u.username
        from comments c join users u on u.id = c.user_id
        where c.document_id = #{documentId} and c.parent_id is null
        order by c.created_at desc
        """)
    List<Map<String, Object>> listRootByDocument(Long documentId);

    @Select("""
        select c.*, u.nickname, u.username
        from comments c join users u on u.id = c.user_id
        where c.parent_id = #{parentId}
        order by c.created_at asc
        """)
    List<Map<String, Object>> listReplies(Long parentId);
}
