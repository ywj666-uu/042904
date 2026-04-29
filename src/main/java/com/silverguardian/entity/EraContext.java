package com.silverguardian.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("era_context")
public class EraContext {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String eraName;

    private Integer decade;

    private Integer yearStart;

    private Integer yearEnd;

    private String category;

    private String title;

    private String content;

    private String summary;

    private String keywords;

    private String imageUrls;

    private String relatedEvents;

    private Float importance;

    private String source;

    private String language;

    private String region;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    @TableLogic
    private Boolean isDeleted;

    public enum EraCategory {
        HISTORICAL_EVENT("historical_event", "历史事件"),
        SOCIAL_CHANGE("social_change", "社会变革"),
        CULTURAL_TREND("cultural_trend", "文化潮流"),
        MUSIC("music", "音乐"),
        MOVIE("movie", "电影"),
        TV_SHOW("tv_show", "电视剧"),
        FOOD("food", "美食"),
        FASHION("fashion", "时尚"),
        TECHNOLOGY("technology", "科技"),
        POLITICS("politics", "政治"),
        ECONOMY("economy", "经济"),
        SPORTS("sports", "体育"),
        LITERATURE("literature", "文学"),
        EDUCATION("education", "教育"),
        FAMILY_LIFE("family_life", "家庭生活"),
        WORK_LIFE("work_life", "工作生活");

        private final String code;
        private final String name;

        EraCategory(String code, String name) {
            this.code = code;
            this.name = name;
        }

        public String getCode() {
            return code;
        }

        public String getName() {
            return name;
        }
    }

    public enum EraDecade {
        DECADE_1940s(1940, "1940年代"),
        DECADE_1950s(1950, "1950年代"),
        DECADE_1960s(1960, "1960年代"),
        DECADE_1970s(1970, "1970年代"),
        DECADE_1980s(1980, "1980年代"),
        DECADE_1990s(1990, "1990年代"),
        DECADE_2000s(2000, "2000年代");

        private final int decade;
        private final String name;

        EraDecade(int decade, String name) {
            this.decade = decade;
            this.name = name;
        }

        public int getDecade() {
            return decade;
        }

        public String getName() {
            return name;
        }
    }
}
