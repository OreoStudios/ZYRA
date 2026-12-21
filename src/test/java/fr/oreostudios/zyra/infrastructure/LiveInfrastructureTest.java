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
    @Test void redis() throws Exception {
        try(var socket = new java.net.Socket()) {
            socket.connect(new java.net.InetSocketAddress(env("ZYRA_REDIS_HOST"),Integer.parseInt(env("ZYRA_REDIS_PORT"))),5000);
            socket.setSoTimeout(5000);
            var input = new java.io.BufferedReader(new java.io.InputStreamReader(socket.getInputStream(),java.nio.charset.StandardCharsets.UTF_8));
            var output = socket.getOutputStream();
            String key = "zyra-test:" + UUID.randomUUID();
            assertEquals("+OK", redisCommand(input,output,"AUTH",env("REDIS_PASSWORD")));
            assertEquals("+OK", redisCommand(input,output,"SET",key,"test","EX","60"));
            assertEquals("$4", redisCommand(input,output,"GET",key));
            assertEquals("test",input.readLine());
            assertEquals(":1",redisCommand(input,output,"DEL",key));
        }
    }
    private String redisCommand(java.io.BufferedReader input, java.io.OutputStream output,String... args) throws Exception {
        var request = new java.io.ByteArrayOutputStream();
        request.write(("*"+args.length+"\r\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        for(String arg:args) {
            byte[] bytes=arg.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            request.write(("$"+bytes.length+"\r\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
            request.write(bytes);
            request.write(new byte[]{13,10});
        }
        output.write(request.toByteArray());
        output.flush();
        return input.readLine();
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
