package fr.oreostudios.zyra.infrastructure;

import io.minio.*;
import java.io.*;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("infrastructure")
public class MinioStorage {
    private static final int MAX_BYTES = 25 * 1024 * 1024;
    private final MinioClient client;
    private final String bucket;
    public MinioStorage(@Value("${zyra.infrastructure.minio-url}") String url,
                        @Value("${zyra.infrastructure.minio-access-key}") String access,
                        @Value("${zyra.infrastructure.minio-secret-key}") String secret,
                        @Value("${zyra.infrastructure.minio-bucket:zyra-assets}") String bucket) {
        if (access.isBlank() || secret.isBlank()) throw new IllegalArgumentException("Storage credentials required");
        this.client = MinioClient.builder().endpoint(url).credentials(access,secret).build();
        this.client.setTimeout(5000,30000,30000);
        this.bucket = bucket;
    }
    // Internal only: callers must verify workspace and asset ownership independently.
    public void upload(UUID owner, UUID workspace, UUID asset, byte[] bytes) throws Exception {
        validate(bytes);
        client.putObject(PutObjectArgs.builder().bucket(bucket)
                .object(ObjectKey.asset(owner,workspace,asset))
                .stream(new ByteArrayInputStream(bytes),bytes.length,-1)
                .contentType("application/octet-stream").build());
    }
    public byte[] download(UUID owner, UUID workspace, UUID asset) throws Exception {
        try (var stream = client.getObject(GetObjectArgs.builder().bucket(bucket)
                .object(ObjectKey.asset(owner,workspace,asset)).build())) {
            byte[] bytes = stream.readNBytes(MAX_BYTES + 1);
            validate(bytes);
            return bytes;
        }
    }
    static void validate(byte[] bytes) {
        if (bytes == null || bytes.length == 0 || bytes.length > MAX_BYTES)
            throw new IllegalArgumentException("Invalid asset size");
    }
}
