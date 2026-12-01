package com.fantasylibrary.service;

import com.fantasylibrary.persistence.mapper.DownloadStatisticsMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class DownloadStatistics {
    private static final Logger LOGGER = LoggerFactory.getLogger(DownloadStatistics.class);

    private final ObjectProvider<DownloadStatisticsMapper> downloads;
    private final ObjectProvider<TransactionTemplate> transactions;

    public DownloadStatistics(ObjectProvider<DownloadStatisticsMapper> downloads,
                              ObjectProvider<TransactionTemplate> transactions) {
        this.downloads = downloads;
        this.transactions = transactions;
    }

    public void completed(long nodeId) {
        var mapper = downloads.getIfAvailable();
        var transaction = transactions.getIfAvailable();
        if (mapper == null || transaction == null) return;

        try {
            transaction.executeWithoutResult(status -> {
                mapper.prepareDownloadTotal(nodeId);
                mapper.countDownload(nodeId);
            });
        } catch (RuntimeException failure) {
            LOGGER.warn("Could not record a completed download for source {}", nodeId, failure);
        }
    }
}
