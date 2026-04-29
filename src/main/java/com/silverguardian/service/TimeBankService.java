package com.silverguardian.service;

import com.silverguardian.dto.TimeBankDTO;
import com.silverguardian.entity.TimeBankAccount;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public interface TimeBankService {

    TimeBankAccount createAccount(Long userId);

    TimeBankAccount getAccount(Long userId);

    TimeBankDTO.AccountSummaryDTO getAccountSummary(Long userId);

    BigDecimal getBalance(Long userId);

    TimeBankDTO.DashboardDTO getDashboard(Long userId);

    TimeBankDTO.ServiceRecordDTO createService(TimeBankDTO.ServiceCreateDTO dto, Long providerId);

    TimeBankDTO.ServiceRecordDTO acceptService(Long serviceId, Long receiverId);

    TimeBankDTO.ServiceRecordDTO startService(Long serviceId, Long userId);

    TimeBankDTO.ServiceRecordDTO completeService(TimeBankDTO.ServiceCompleteDTO dto, Long userId);

    TimeBankDTO.ServiceRecordDTO verifyService(TimeBankDTO.ServiceVerifyDTO dto, Long userId);

    TimeBankDTO.ServiceRecordDTO cancelService(Long serviceId, Long userId, String reason);

    TimeBankDTO.ServiceRecordDTO rejectService(Long serviceId, Long userId, String reason);

    TimeBankDTO.ServiceRecordDTO getServiceById(Long serviceId);

    List<TimeBankDTO.ServiceRecordDTO> getServicesByUser(Long userId, String status, String role);

    List<TimeBankDTO.ServiceRecordDTO> getServicesAsProvider(Long userId, String status);

    List<TimeBankDTO.ServiceRecordDTO> getServicesAsReceiver(Long userId, String status);

    TimeBankDTO.TransactionDTO transferHours(TimeBankDTO.TransferDTO dto, Long fromUserId);

    TimeBankDTO.TransactionDTO donateHours(TimeBankDTO.DonationDTO dto, Long userId);

    TimeBankDTO.TransactionDTO getTransactionById(Long transactionId);

    List<TimeBankDTO.TransactionDTO> getTransactionsByUser(Long userId, String type, Integer limit);

    String generateTransactionHash(Long fromUserId, Long toUserId, BigDecimal amount, String type);

    TimeBankDTO.BlockDTO getBlockById(Long blockId);

    TimeBankDTO.BlockDTO getBlockByNumber(Long blockNumber);

    List<TimeBankDTO.BlockSimpleDTO> getRecentBlocks(Integer limit);

    TimeBankDTO.BlockDTO mineBlock(Long minerId);

    Long getLatestBlockNumber();

    boolean verifyTransaction(String transactionHash);

    boolean verifyBlock(Long blockNumber);

    String getChainHash();

    void verifyCompletedServices();

    void minePendingTransactions();

    TimeBankDTO.ExchangeRequestDTO createExchangeRequest(TimeBankDTO.ExchangeCreateDTO dto, Long userId);

    TimeBankDTO.ExchangeRequestDTO cancelExchangeRequest(Long requestId, Long userId);

    TimeBankDTO.ExchangeRequestDTO getExchangeRequestById(Long requestId);

    List<TimeBankDTO.ExchangeRequestDTO> getExchangeRequestsByUser(Long userId, String status);

    List<TimeBankDTO.ExchangeItemDTO> getExchangeItems(String category, String status);

    TimeBankDTO.ExchangeItemDTO getExchangeItemById(Long itemId);

    TimeBankDTO.StatisticDTO getStatistics();

    Map<String, Object> getStatisticsByDateRange(LocalDate startDate, LocalDate endDate);

    void initServiceTypes();

    void initExchangeItems();

    void addHours(Long userId, BigDecimal amount, String description, String referenceType, Long referenceId);

    void subtractHours(Long userId, BigDecimal amount, String description, String referenceType, Long referenceId);
}
