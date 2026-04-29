package com.silverguardian.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.silverguardian.entity.EraContext;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface EraContextMapper extends BaseMapper<EraContext> {

    @Select("SELECT * FROM era_context WHERE decade = #{decade} AND is_deleted = 0 ORDER BY importance DESC")
    List<EraContext> findByDecade(@Param("decade") Integer decade);

    @Select("SELECT * FROM era_context WHERE decade = #{decade} AND category = #{category} AND is_deleted = 0 ORDER BY importance DESC")
    List<EraContext> findByDecadeAndCategory(@Param("decade") Integer decade, @Param("category") String category);

    @Select("SELECT * FROM era_context WHERE year_start <= #{year} AND year_end >= #{year} AND is_deleted = 0 ORDER BY importance DESC")
    List<EraContext> findByYear(@Param("year") Integer year);

    @Select("SELECT * FROM era_context WHERE category = #{category} AND is_deleted = 0 ORDER BY decade, importance DESC")
    List<EraContext> findByCategory(@Param("category") String category);

    @Select("SELECT * FROM era_context WHERE (title LIKE CONCAT('%', #{keyword}, '%') OR keywords LIKE CONCAT('%', #{keyword}, '%')) AND is_deleted = 0")
    List<EraContext> searchByKeyword(@Param("keyword") String keyword);

    @Select("SELECT DISTINCT decade FROM era_context WHERE is_deleted = 0 ORDER BY decade")
    List<Integer> findAllDecades();

    @Select("SELECT DISTINCT category FROM era_context WHERE is_deleted = 0")
    List<String> findAllCategories();
}
