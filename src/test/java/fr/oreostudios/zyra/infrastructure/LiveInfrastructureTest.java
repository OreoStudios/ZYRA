package fr.oreostudios.zyra.infrastructure;

import java.sql.DriverManager;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="ZYRA_LIVE_TESTS", matches="true")
class LiveInfrastructureTest {
    private String env(String key) {
        return java.util.Objects.requireNonNull(System.getenv(key),key);
    }
    @Test void postgres() throws Exception {
        try(var connection = DriverManager.getConnection(env("ZYRA_JDBC_URL"),env("ZYRA_DB_USER"),env("POSTGRES_PASSWORD"));
            var statement = connection.createStatement();
            var result = statement.executeQuery("SELECT 1")) {
            assertTrue(result.next());
            assertEquals(1,result.getInt(1));
        }
    }
    @Test void qdrant() {
        assertTrue(new QdrantConnection(env("ZYRA_QDRANT_URL"),env("QDRANT_API_KEY")).reachable());
    }
    @Test void minio() throws Exception {
        var storage = new MinioStorage(env("ZYRA_MINIO_URL"),env("MINIO_ACCESS_KEY"),env("MINIO_SECRET_KEY"),env("ZYRA_TEST_BUCKET"));
        var owner=UUID.randomUUID(); var workspace=UUID.randomUUID(); var asset=UUID.randomUUID();
        byte[] expected={1,2,3,4};
        storage.upload(owner,workspace,asset,expected);
        assertArrayEquals(expected,storage.download(owner,workspace,asset));
    }
}
