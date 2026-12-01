package com.fantasylibrary.service;

import com.fantasylibrary.download.DownloadCompletionFilter;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DownloadCompletionFilterTest {
    private final List<Long> completed = new ArrayList<>();
    private final DownloadCompletionFilter filter = new DownloadCompletionFilter(new DownloadStatistics(null, null) {
        @Override
        public void completed(long nodeId) {
            completed.add(nodeId);
        }
    });

    @Test
    void recordsOnlyAfterWritingAndFlushingTheFullAttachment() throws Exception {
        var response = new MockHttpServletResponse();
        filter.doFilter(request("GET"), response, (req, res) -> {
            attachment(res);
            res.getOutputStream().write(new byte[3]);
            assertThat(completed).isEmpty();
        });
        assertThat(completed).containsExactly(12L);
    }

    @Test
    void neverCountsIncompleteHeadOrRangeResponses() throws Exception {
        filter.doFilter(request("GET"), new MockHttpServletResponse(), (req, res) -> {
            attachment(res);
            res.getOutputStream().write(new byte[2]);
        });
        filter.doFilter(request("HEAD"), new MockHttpServletResponse(), (req, res) -> attachment(res));
        var range = request("GET");
        range.addHeader(HttpHeaders.RANGE, "bytes=0-2");
        filter.doFilter(range, new MockHttpServletResponse(), (req, res) -> {
            attachment(res);
            res.getOutputStream().write(new byte[3]);
        });
        assertThat(completed).isEmpty();
    }

    @Test
    void streamErrorsDoNotUpdateStatistics() {
        assertThatThrownBy(() -> filter.doFilter(request("GET"), new MockHttpServletResponse(), (req, res) -> {
            attachment(res);
            res.getOutputStream().write(new byte[2]);
            throw new IOException("client disconnected");
        })).isInstanceOf(IOException.class);
        assertThat(completed).isEmpty();
    }

    private static MockHttpServletRequest request(String method) {
        return new MockHttpServletRequest(method, "/api/game-downloads/12/file");
    }

    private static void attachment(ServletResponse response) {
        response.setContentLength(3);
        response.setContentType(MediaType.APPLICATION_OCTET_STREAM_VALUE);
        ((HttpServletResponse) response).setHeader(HttpHeaders.CONTENT_DISPOSITION, "attachment");
    }
}
