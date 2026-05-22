package com.bishe.collabdoc.service;

import com.bishe.collabdoc.entity.OperationLog;
import com.bishe.collabdoc.mapper.OperationLogMapper;
import org.springframework.stereotype.Service;

@Service
public class LogService {
    private final OperationLogMapper logMapper;

    public LogService(OperationLogMapper logMapper) {
        this.logMapper = logMapper;
    }

    public void log(Long userId, String action, String targetType, Long targetId, String detail) {
        OperationLog log = new OperationLog();
        log.setUserId(userId);
        log.setAction(action);
        log.setTargetType(targetType);
        log.setTargetId(targetId);
        log.setDetail(detail);
        logMapper.insert(log);
    }
}
