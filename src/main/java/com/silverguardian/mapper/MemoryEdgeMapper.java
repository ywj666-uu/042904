package com.silverguardian.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.silverguardian.entity.MemoryEdge;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface MemoryEdgeMapper extends BaseMapper<MemoryEdge> {

    @Select("SELECT * FROM memory_edge WHERE user_id = #{userId} AND is_deleted = 0")
    List<MemoryEdge> findByUserId(@Param("userId") Long userId);

    @Select("SELECT * FROM memory_edge WHERE source_node_id = #{nodeId} AND is_deleted = 0")
    List<MemoryEdge> findBySourceNodeId(@Param("nodeId") Long nodeId);

    @Select("SELECT * FROM memory_edge WHERE target_node_id = #{nodeId} AND is_deleted = 0")
    List<MemoryEdge> findByTargetNodeId(@Param("nodeId") Long nodeId);

    @Select("SELECT * FROM memory_edge WHERE (source_node_id = #{nodeId} OR target_node_id = #{nodeId}) AND is_deleted = 0")
    List<MemoryEdge> findConnectedToNode(@Param("nodeId") Long nodeId);

    @Select("SELECT * FROM memory_edge WHERE user_id = #{userId} AND relation_type = #{relationType} AND is_deleted = 0")
    List<MemoryEdge> findByRelationType(@Param("userId") Long userId, @Param("relationType") String relationType);

    @Select("SELECT COUNT(*) FROM memory_edge WHERE user_id = #{userId} AND is_deleted = 0")
    Integer countByUserId(@Param("userId") Long userId);
}
