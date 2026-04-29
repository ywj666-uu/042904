package com.yinfa.silverguardian.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.yinfa.silverguardian.dto.DiaryDTO;
import com.yinfa.silverguardian.entity.Diary;

public interface DiaryService extends IService<Diary> {

    Diary publishDiary(DiaryDTO dto);

    Page<Diary> getMyDiaries(Integer pageNum, Integer pageSize);

    Page<Diary> getPublicDiaries(Integer pageNum, Integer pageSize, String keyword);

    Diary getDiaryDetail(Long id);

    void updateDiary(Long id, DiaryDTO dto);

    void deleteDiary(Long id);

    Page<Diary> getUserDiaries(Long userId, Integer pageNum, Integer pageSize);
}
