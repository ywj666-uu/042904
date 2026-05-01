package com.yinfa.silverguardian.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.yinfa.silverguardian.dto.GuardianContactDTO;
import com.yinfa.silverguardian.entity.GuardianContact;

import java.util.List;

public interface GuardianContactService extends IService<GuardianContact> {

    List<GuardianContact> getMyContacts();

    void addContact(GuardianContactDTO dto);

    void updateContact(Long id, GuardianContactDTO dto);

    void deleteContact(Long id);

    void setPrimaryContact(Long id);

    List<GuardianContact> getPrimaryContactsByUserId(Long userId);
}
