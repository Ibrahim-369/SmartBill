# Builds the React app and the Java server into one image.
# Vercel (Container runtime) and any other Docker host can run it.

# 1. Build the React front end
FROM node:22-alpine AS web
WORKDIR /build/frontend
COPY frontend/package*.json ./
RUN npm install
COPY frontend/ ./
RUN npm run build

# 2. Compile the Java server
FROM eclipse-temurin:21-jdk AS java
WORKDIR /build
COPY src ./src
RUN mkdir out && javac -d out $(find src -name "*.java")

# 3. Small runtime image
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=java /build/out ./out
COPY --from=web /build/frontend/dist ./frontend/dist

# Vercel sends traffic to port 80 unless a PORT variable says otherwise.
# /tmp is the writable folder on Vercel, so data lives there (it is temporary, see README).
ENV HOST=0.0.0.0 \
    PORT=80 \
    DATA_DIR=/tmp/smartbill-data \
    COOKIE_SECURE=true
EXPOSE 80
CMD ["java", "-XX:+UseSerialGC", "-XX:MaxRAMPercentage=70", "-cp", "out", "com.smartbill.Main"]
