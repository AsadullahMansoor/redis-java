# redis-java

![redis-java preview](preview.svg)

A minimal, zero-dependency Redis-compatible TCP server written in Java 21 using virtual threads and RESP2 framing.

## Supported Commands
- `PING [message]`
- `ECHO <message>`
- `SET <key> <value> [EX seconds | PX milliseconds]`
- `GET <key>`
- `DEL <key ...>`
- `EXISTS <key ...>`
- `TTL <key>`
- `KEYS`
- `QUIT`

## Build & Run
```bash
javac -d out src/*.java
java -cp out RedisServer 6379
```

## Run Tests
```bash
javac -d out src/*.java tests/*.java
java -cp out RedisServerTest
```
