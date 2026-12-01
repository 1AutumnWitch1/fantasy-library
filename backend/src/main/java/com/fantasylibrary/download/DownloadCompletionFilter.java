package com.fantasylibrary.download;

import com.fantasylibrary.service.DownloadStatistics;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletResponseWrapper;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.regex.Pattern;

@Component
public class DownloadCompletionFilter extends OncePerRequestFilter {
    private static final Pattern DOWNLOAD = Pattern.compile("/api/game-downloads/([0-9]{1,18})/file");
    private final DownloadStatistics statistics;

    public DownloadCompletionFilter(DownloadStatistics statistics) {
        this.statistics = statistics;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        var match = DOWNLOAD.matcher(path);
        if (!"GET".equals(request.getMethod()) || !match.matches() || request.getHeader(HttpHeaders.RANGE) != null) {
            chain.doFilter(request, response);
            return;
        }

        var transfer = new Transfer(response);
        chain.doFilter(request, transfer);
        String length = response.getHeader(HttpHeaders.CONTENT_LENGTH);
        if (response.getStatus() == HttpServletResponse.SC_OK && transfer.written > 0
                && Long.toString(transfer.written).equals(length)
                && MediaType.APPLICATION_OCTET_STREAM_VALUE.equals(response.getContentType())
                && response.containsHeader(HttpHeaders.CONTENT_DISPOSITION)) {
            response.flushBuffer();
            statistics.completed(Long.parseLong(match.group(1)));
        }
    }

    private static final class Transfer extends HttpServletResponseWrapper {
        private long written;
        private ServletOutputStream stream;

        Transfer(HttpServletResponse response) {
            super(response);
        }

        @Override
        public ServletOutputStream getOutputStream() throws IOException {
            if (stream == null) {
                var delegate = super.getOutputStream();
                stream = new ServletOutputStream() {
                    @Override
                    public void write(int value) throws IOException {
                        delegate.write(value);
                        written++;
                    }

                    @Override
                    public void write(byte[] buffer, int offset, int length) throws IOException {
                        delegate.write(buffer, offset, length);
                        written += length;
                    }

                    @Override
                    public void flush() throws IOException {
                        delegate.flush();
                    }

                    @Override
                    public void close() throws IOException {
                        delegate.close();
                    }

                    @Override
                    public boolean isReady() {
                        return delegate.isReady();
                    }

                    @Override
                    public void setWriteListener(WriteListener listener) {
                        delegate.setWriteListener(listener);
                    }
                };
            }
            return stream;
        }
    }
}
