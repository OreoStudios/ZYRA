# Native OW build: the OW compiler (Java) only runs here; the bot itself is an LLVM binary.
FROM debian:trixie AS build
ARG OW_LANG_COMMIT=6bc857e5eac57edcced263a7b75a498fff6f72e3
RUN apt-get update && apt-get install -y --no-install-recommends \
      openjdk-21-jdk-headless maven git ca-certificates clang pkg-config \
      libyaml-dev libcurl4-openssl-dev libssl-dev libsqlite3-dev libjson-c-dev \
    && rm -rf /var/lib/apt/lists/*
RUN git clone --filter=blob:none https://github.com/OW-Programing-Language/ow-lang.git /ow-lang \
    && git -C /ow-lang checkout -q "$OW_LANG_COMMIT" \
    && mvn -q -B -ntp -f /ow-lang/pom.xml -DskipTests package
WORKDIR /bot
COPY dependencies.yml dependencies.lock.y[m]l ./
COPY main.ow ./
COPY src ./src
COPY tests ./tests
RUN java -jar /ow-lang/target/OwIDE.jar deps install
ENV NATIVE_LIBS="yaml-0.1 libcurl openssl sqlite3 json-c"
# The C runtime comes from the pinned owsystem dependency, the same commit as the OW sources.
RUN SYS=.ow/deps/owsystem/native-system \
    && for t in tests/*.ow; do \
         java -jar /ow-lang/target/OwIDE.jar llvm "$t" /tmp/test.ll \
         && clang -O1 /tmp/test.ll $SYS/ow_system.c $SYS/ow_system_extra.c $(pkg-config --cflags --libs $NATIVE_LIBS) -o /tmp/test \
         && /tmp/test || exit 1; \
       done \
    && java -jar /ow-lang/target/OwIDE.jar llvm main.ow /tmp/bot.ll \
    && clang -O2 /tmp/bot.ll $SYS/ow_system.c $SYS/ow_system_extra.c $(pkg-config --cflags --libs $NATIVE_LIBS) -o /bot/zyra-bot

FROM debian:trixie-slim
RUN apt-get update && apt-get install -y --no-install-recommends \
      ca-certificates libcurl4t64 libyaml-0-2 libsqlite3-0 libjson-c5 libssl3t64 \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --system --uid 10001 --home /app bot && mkdir -p /app
COPY --from=build /bot/zyra-bot /app/zyra-bot
USER bot
WORKDIR /app
# Line-buffered stdout so each status line reaches the container logs immediately.
CMD ["stdbuf", "-oL", "-eL", "/app/zyra-bot"]
