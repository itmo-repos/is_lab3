package ru.itmo.is.importfile;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.enterprise.context.ApplicationScoped;
import java.net.URI;
import java.time.Duration;
import java.util.Optional;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;

@ApplicationScoped
public class ImportFileStorage {

    private S3Client s3;
    private String bucket;

    @PostConstruct
    void open() {
        bucket = requiredEnv("LAB3_S3_BUCKET");
        s3 = S3Client.builder()
                .endpointOverride(URI.create(requiredEnv("LAB3_S3_ENDPOINT")))
                .forcePathStyle(true)
                .region(Region.US_EAST_1) // Формальность
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(
                        requiredEnv("LAB3_S3_ACCESS_KEY"), requiredEnv("LAB3_S3_SECRET_KEY")))) // Логин пароль
                .httpClientBuilder(UrlConnectionHttpClient.builder()
                        .connectionTimeout(Duration.ofSeconds(2)) // Таймауты разные:
                        .socketTimeout(Duration.ofSeconds(3)))
                .overrideConfiguration(config -> config
                        .apiCallAttemptTimeout(Duration.ofSeconds(4))
                        .apiCallTimeout(Duration.ofSeconds(8)))
                .build();
    }

    public void put(String key, byte[] contents) {
        s3.putObject(request -> request.bucket(bucket).key(key).contentType("application/octet-stream"),
                RequestBody.fromBytes(contents));
    }

    public Optional<byte[]> get(String key) {
        try {
            return Optional.of(s3.getObjectAsBytes(request -> request.bucket(bucket).key(key)).asByteArray());
        } catch (NoSuchKeyException missing) {
            return Optional.empty();
        }
    }

    public void delete(String key) {
        s3.deleteObject(request -> request.bucket(bucket).key(key));
    }

    @PreDestroy
    void close() {
        s3.close();
    }

    private static String requiredEnv(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Задайте переменную окружения " + name);
        }
        return value;
    }
}
