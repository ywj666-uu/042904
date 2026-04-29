package com.silverguardian.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Data
public class TimeBankDTO {

    @Data
    public static class AccountSummaryDTO {
        private Long accountId;
        private Long userId;
        private String accountAddress;
        private BigDecimal balanceHours;
        private BigDecimal totalEarnedHours;
        private BigDecimal totalSpentHours;
        private BigDecimal totalDonatedHours;
        private Integer totalTransactions;
        private Integer totalServicesProvided;
        private Integer totalServicesReceived;
        private Integer trustScore;
        private String accountStatus;
        private LocalDateTime lastTransactionAt;
        private Double averageProviderRating;
        private Double averageReceiverRating;
    }

    @Data
    public static class ServiceRecordDTO {
        private Long id;
        private String serviceCode;
        private Long providerId;
        private String providerName;
        private Long receiverId;
        private String receiverName;
        private String serviceType;
        private String serviceTypeName;
        private String title;
        private String description;
        private LocalDateTime scheduledAt;
        private LocalDateTime startedAt;
        private LocalDateTime completedAt;
        private BigDecimal actualHours;
        private BigDecimal agreedHours;
        private String location;
        private String address;
        private String status;
        private String statusName;
        private String providerNotes;
        private String receiverNotes;
        private Integer providerRating;
        private String providerFeedback;
        private Integer receiverRating;
        private String receiverFeedback;
        private String transactionHash;
        private Long blockId;
        private LocalDateTime createdAt;
    }

    @Data
    public static class ServiceCreateDTO {
        private String serviceType;
        private String title;
        private String description;
        private LocalDateTime scheduledAt;
        private BigDecimal agreedHours;
        private String location;
        private String address;
        private Long receiverId;
    }

    @Data
    public static class ServiceCompleteDTO {
        private Long serviceId;
        private BigDecimal actualHours;
        private String providerNotes;
        private Integer receiverRating;
        private String receiverFeedback;
    }

    @Data
    public static class ServiceVerifyDTO {
        private Long serviceId;
        private Integer providerRating;
        private String providerFeedback;
    }

    @Data
    public static class TransactionDTO {
        private Long id;
        private String transactionHash;
        private Long blockId;
        private String transactionType;
        private String transactionTypeName;
        private Long fromUserId;
        private String fromUserName;
        private Long toUserId;
        private String toUserName;
        private BigDecimal amountHours;
        private String description;
        private String referenceType;
        private Long referenceId;
        private String status;
        private LocalDateTime timestamp;
        private LocalDateTime createdAt;
    }

    @Data
    public static class TransactionCreateDTO {
        private String transactionType;
        private Long toUserId;
        private BigDecimal amountHours;
        private String description;
    }

    @Data
    public static class BlockDTO {
        private Long id;
        private Long blockNumber;
        private String hash;
        private String previousHash;
        private String merkleRoot;
        private Integer nonce;
        private Long difficulty;
        private Integer transactionCount;
        private Long minerId;
        private String minerName;
        private BigDecimal miningReward;
        private LocalDateTime timestamp;
        private String status;
        private List<TransactionDTO> transactions;
    }

    @Data
    public static class BlockSimpleDTO {
        private Long blockNumber;
        private String hash;
        private String previousHash;
        private Integer transactionCount;
        private LocalDateTime timestamp;
    }

    @Data
    public static class ExchangeItemDTO {
        private Long id;
        private String itemCode;
        private String itemName;
        private String category;
        private String categoryName;
        private String description;
        private String imageUrl;
        private BigDecimal costHours;
        private BigDecimal originalCostHours;
        private Integer stock;
        private Integer totalStock;
        private Integer exchangeLimit;
        private Integer dailyLimit;
        private Integer monthlyLimit;
        private String status;
        private String statusName;
        private LocalDateTime validFrom;
        private LocalDateTime validTo;
        private String provider;
        private String terms;
    }

    @Data
    public static class ExchangeCreateDTO {
        private Long itemId;
        private Integer quantity;
        private String recipientName;
        private String recipientPhone;
        private String deliveryAddress;
    }

    @Data
    public static class ExchangeRequestDTO {
        private Long id;
        private String requestCode;
        private Long userId;
        private String userName;
        private Long itemId;
        private String itemCode;
        private String itemName;
        private Integer quantity;
        private BigDecimal costHours;
        private BigDecimal totalCostHours;
        private String status;
        private String statusName;
        private String rejectReason;
        private LocalDateTime confirmedAt;
        private LocalDateTime deliveredAt;
        private String deliveryNotes;
        private String recipientName;
        private String recipientPhone;
        private String deliveryAddress;
        private String transactionHash;
        private LocalDateTime createdAt;
    }

    @Data
    public static class DashboardDTO {
        private AccountSummaryDTO account;
        private Integer pendingServicesAsProvider;
        private Integer pendingServicesAsReceiver;
        private Integer completedServicesThisMonth;
        private BigDecimal earnedHoursThisMonth;
        private BigDecimal spentHoursThisMonth;
        private Integer unreadNotifications;
        private List<ServiceRecordDTO> recentServices;
        private List<TransactionDTO> recentTransactions;
    }

    @Data
    public static class StatisticDTO {
        private Long totalAccounts;
        private Long totalServicesProvided;
        private BigDecimal totalHoursInSystem;
        private BigDecimal totalHoursExchanged;
        private Long totalTransactions;
        private Long totalBlocks;
        private Map<String, Long> serviceTypeDistribution;
        private Map<String, Long> transactionTypeDistribution;
    }

    @Data
    public static class TransferDTO {
        private Long toUserId;
        private String toUserPhone;
        private BigDecimal amountHours;
        private String memo;
    }

    @Data
    public static class DonationDTO {
        private BigDecimal amountHours;
        private String purpose;
        private String note;
    }
}
