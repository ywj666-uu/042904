package com.silverguardian.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.Map;

@Data
@TableName("block")
public class Block {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long blockNumber;

    private String hash;

    private String previousHash;

    private String merkleRoot;

    private Integer nonce;

    private Long difficulty;

    private Integer version;

    private Integer transactionCount;

    private String transactions;

    private Long minerId;

    private String minerAddress;

    private BigDecimal miningReward;

    private LocalDateTime timestamp;

    private String status;

    private String extraData;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    @TableLogic
    private Boolean isDeleted;

    @TableField(exist = false)
    private Map<String, Object> extra;

    public enum BlockStatus {
        PENDING("pending", "待处理"),
        MINING("mining", "挖矿中"),
        MINED("mined", "已挖出"),
        CONFIRMED("confirmed", "已确认"),
        FORKED("forked", "分叉"),
        ORPHANED("orphaned", "孤块");

        private final String code;
        private final String name;

        BlockStatus(String code, String name) {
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
}
