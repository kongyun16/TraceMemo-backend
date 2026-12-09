package com.kongyun.tracememobackend.manager;

import com.kongyun.tracememobackend.config.CosClientConfig;
import com.qcloud.cos.COSClient;
import com.qcloud.cos.model.ObjectMetadata;
import com.qcloud.cos.model.PutObjectRequest;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.IOException;

/** 项目资料通过服务端读写COS，数据库仅记录对象标识。 */
@Component
@RequiredArgsConstructor
public class CosManager {
    private final COSClient cosClient;
    private final CosClientConfig cosClientConfig;

    public void putObject(String objectKey, byte[] content) {
        ObjectMetadata metadata = new ObjectMetadata();
        metadata.setContentLength(content.length);
        metadata.setContentType("application/octet-stream");
        cosClient.putObject(
                new PutObjectRequest(
                        cosClientConfig.getBucket(),
                        objectKey,
                        new ByteArrayInputStream(content),
                        metadata));
    }

    public byte[] getObject(String objectKey) throws IOException {
        try (var object = cosClient.getObject(cosClientConfig.getBucket(), objectKey);
                var input = object.getObjectContent()) {
            byte[] content = input.readNBytes(5 * 1024 * 1024 + 1);
            if (content.length > 5 * 1024 * 1024) {
                throw new IOException("资料超过5MB读取上限");
            }
            return content;
        }
    }

    public void deleteObject(String objectKey) {
        cosClient.deleteObject(cosClientConfig.getBucket(), objectKey);
    }
}
