package com.bishe.collabdoc.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.bishe.collabdoc.entity.Permission;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface PermissionMapper extends BaseMapper<Permission> {
    @Select("select * from permissions where document_id = #{documentId} and user_id = #{userId} limit 1")
    Permission findByDocAndUser(Long documentId, Long userId);

    @Select("""
        select p.*, u.username, u.nickname
        from permissions p join users u on u.id = p.user_id
        where p.document_id = #{documentId}
        order by p.created_at desc
        """)
    List<Map<String, Object>> listByDocument(Long documentId);
}
