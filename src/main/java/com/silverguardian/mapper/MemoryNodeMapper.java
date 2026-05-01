package com.silverguardian.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.silverguardian.entity.MemoryNode;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface MemoryNodeMapper extends BaseMapper<MemoryNode> {

    @Select("SELECT * FROM memory_node WHERE user_id = #{userId} AND is_deleted = 0 ORDER BY year_start")
    List<MemoryNode> findByUserId(@Param("userId") Long userId);

    @Select("SELECT * FROM memory_node WHERE user_id = #{userId} AND decade = #{decade} AND is_deleted = 0")
    List<MemoryNode> findByUserIdAndDecade(@Param("userId") Long userId, @Param("decade") Integer decade);

    @Select("SELECT * FROM memory_node WHERE user_id = #{userId} AND node_type = #{nodeType} AND is_deleted = 0")
    List<MemoryNode> findByUserIdAndType(@Param("userId") Long userId, @Param("nodeType") String nodeType);

    @Select("SELECT * FROM memory_node WHERE user_id = #{userId} AND emotion_tag = #{emotionTag} AND is_deleted = 0")
    List<MemoryNode> findByUserIdAndEmotion(@Param("userId") Long userId, @Param("emotionTag") String emotionTag);

    @Select("SELECT * FROM memory_node WHERE user_id = #{userId} AND keywords LIKE CONCAT('%', #{keyword}, '%') AND is_deleted = 0")
    List<MemoryNode> searchByKeyword(@Param("userId") Long userId, @Param("keyword") String keyword);

    @Select("SELECT DISTINCT decade FROM memory_node WHERE user_id = #{userId} AND is_deleted = 0 ORDER BY decade")
    List<Integer> findUserDecades(@Param("userId") Long userId);

    @Select("SELECT DISTINCT emotion_tag FROM memory_node WHERE user_id = #{userId} AND is_deleted = 0")
    List<String> findUserEmotionTags(@Param("userId") Long userId);

    @Select("SELECT COUNT(*) FROM memory_node WHERE user_id = #{userId} AND is_deleted = 0")
    Integer countByUserId(@Param("userId") Long userId);

    @Select("SELECT COUNT(*) FROM memory_node WHERE user_id = #{userId} AND decade = #{decade} AND is_deleted = 0")
    Integer countByUserIdAndDecade(@Param("userId") Long userId, @Param("decade") Integer decade);
}
