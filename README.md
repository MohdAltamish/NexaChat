# NexaChat 🔐💬

<div align="center">

**A privacy-first, end-to-end encrypted Android chat application with a Java backend**

[![Android](https://img.shields.io/badge/Android-API%2026%2B-green?logo=android)](https://developer.android.com)
[![Java](https://img.shields.io/badge/Server-Java%2021-orange?logo=openjdk)](https://openjdk.org)
[![MongoDB](https://img.shields.io/badge/Database-MongoDB%20Atlas-brightgreen?logo=mongodb)](https://www.mongodb.com/cloud/atlas)
[![TLS](https://img.shields.io/badge/Transport-TLS%201.3-blue?logo=letsencrypt)](https://en.wikipedia.org/wiki/Transport_Layer_Security)
[![License](https://img.shields.io/badge/License-MIT-purple)](LICENSE)

</div>

---

## 📖 Overview

NexaChat is a **secure, end-to-end encrypted** messaging application built for Android. Messages are encrypted on-device using **AES-256-GCM** and **RSA-2048**, meaning the server **never sees plaintext** — it only stores and routes encrypted ciphertext. Authentication uses **Argon2id** password hashing and **JWT tokens**. All transport is secured by **TLS 1.3**.

> 🔒 **Zero-knowledge architecture**: Even if the server is compromised, no message content is revealed.

---

## ✨ Features

| Feature | Details |
|---|---|
| 🔐 **End-to-End Encryption** | AES-256-GCM for messages, RSA-2048 for key exchange |
| 🛡️ **Secure Authentication** | Argon2id password hashing (64MB, 3 iterations, 2 parallelism) |
| 🎫 **JWT Sessions** | Signed HS256 tokens, 1-hour expiry, only hash stored in DB |
| 🌐 **TLS Transport** | TLS 1.3 minimum (TLS 1.2 fallback) — SSLv3/TLS1.0/1.1 blocked |
| 🚫 **Brute-Force Protection** | Account lockout after 5 failed logins per 15 minutes |
| 📶 **Rate Limiting** | 100 msg/min per user, 10 registrations/IP/hour |
| 📱 **Real-Time Messaging** | Instant delivery if recipient is online, stored for later if offline |
| ✅ **Message Status** | Sent → Delivered → Read receipts |
| ⌨️ **Typing Indicators** | Real-time typing notifications |
| 🗂️ **Offline Cache** | Room database for local message storage |
| 🔔 **Notifications** | Secure push notifications — always shows "🔒 Encrypted message", never plaintext |
| 🌍 **Web Test Client** | Browser-based test interface for server validation |

---

## 🏗️ Architecture

```
┌─────────────────────────────────────────────────────────┐
│                    NexaChat System                       │
│                                                          │
│  ┌─────────────┐    TLS 1.3      ┌──────────────────┐   │
│  │  Android    │◄───Port 8443───►│  Java Server     │   │
│  │  App        │                 │  (SecureChat)    │   │
│  │  (Client)   │   WebSocket     │                  │   │
│  └─────────────┘◄───Port 8080───►│  ┌────────────┐  │   │
│                                  │  │ AuthService│  │   │
│  ┌─────────────┐                 │  │ MsgRouter  │  │   │
│  │  Web Test   │                 │  │ RateLimiter│  │   │
│  │  Client     │◄───Port 8080───►│  └────────────┘  │   │
│  │ (Browser)   │                 └────────┬─────────┘   │
│  └─────────────┘                          │              │
│                                           ▼              │
│                                  ┌──────────────────┐   │
│                                  │  MongoDB Atlas   │   │
│                                  │  securechat_db   │   │
│                                  └──────────────────┘   │
└─────────────────────────────────────────────────────────┘
```

### Message Encryption Flow

```
Client A                          Server                         Client B
   │                                │                               │
   │  SHA-256(password) ────────────►  Argon2id verify              │
   │  RSA-2048 key pair (on-device)  │                               │
   │                                │                               │
   │  AES-256-GCM(plaintext) ───────►  Store ciphertext ────────────►│
   │  RSA-encrypt(AES key) ─────────►  Store encrypted key ─────────►│
   │                                │  (NEVER decrypts)             │
   │                                │                               │
   │                                │   RSA-decrypt(AES key)        │
   │                                │   AES-decrypt(ciphertext) ◄───│
   │                                │                  (Client B)   │
```

---

## 📂 Project Structure

```
NexaChat/
├── app/                                    # Android Application
│   └── src/main/java/com/securechat/app/
│       ├── crypto/                         # Cryptography
│       │   ├── AESCipher.java              # AES-256-GCM encryption/decryption
│       │   ├── RSAKeyManager.java          # RSA-2048 key generation & storage
│       │   ├── KeyStoreManager.java        # Android KeyStore integration
│       │   ├── PasswordHasher.java         # SHA-256 pre-hash before Argon2id
│       │   └── CryptoConstants.java        # Algorithm constants
│       ├── network/                        # Networking
│       │   ├── SocketClient.java           # TLS socket client
│       │   ├── NetworkThread.java          # Background networking thread
│       │   ├── MessageProtocol.java        # JSON message protocol
│       │   ├── TLSConfig.java              # TLS 1.3 client configuration
│       │   └── RetryPolicy.java            # Exponential backoff retry
│       ├── data/                           # Data Layer (MVVM)
│       │   ├── model/                      # Data models
│       │   ├── local/                      # Room database (offline cache)
│       │   └── repository/                 # Repository pattern
│       ├── ui/                             # User Interface
│       │   ├── auth/                       # Login & Registration screens
│       │   ├── home/                       # Conversations list
│       │   ├── chat/                       # Chat screen
│       │   ├── profile/                    # User profile
│       │   └── splash/                     # Splash screen
│       ├── service/                        # Background services
│       │   └── NotificationHelper.java     # Secure push notifications
│       └── utils/                          # Utilities & constants
│
├── server/                                 # Java Backend Server
│   └── src/main/java/com/securechat/server/
│       ├── Server.java                     # Entry point — starts TLS + WebSocket
│       ├── ClientHandler.java              # TLS socket client handler
│       ├── NexaChatWebSocketServer.java    # WebSocket server (port 8080)
│       ├── WebSocketClientHandler.java     # WebSocket client handler
│       ├── AuthService.java                # Login, register, JWT
│       ├── DatabaseService.java            # MongoDB Atlas operations
│       ├── MessageRouter.java              # Real-time message routing
│       ├── RateLimiter.java                # Brute-force protection
│       └── TLSServerConfig.java            # TLS 1.3 server configuration
│   └── src/main/resources/
│       ├── secrets.properties              # ⚠️ Config (not committed)
│       ├── secrets.properties.example      # Template for secrets
│       └── tls/keystore.jks                # TLS keystore
│
└── nexachat-web/
    └── index.html                          # Browser-based test client
```

---

## 🛠️ Tech Stack

### Android App
| Layer | Technology |
|---|---|
| Language | Java 17 |
| Min SDK | API 26 (Android 8.0) |
| Target SDK | API 35 (Android 15) |
| Architecture | MVVM (ViewModel + LiveData) |
| UI | Material Design 3, ViewBinding |
| Encryption | BouncyCastle 1.77 (AES-256-GCM, RSA-2048) |
| Secure Storage | Android KeyStore + EncryptedSharedPreferences |
| Local Cache | Room 2.6.1 |
| JWT | jjwt 0.12.3 |
| Build | Gradle 9.5 |

### Java Server
| Component | Technology |
|---|---|
| Language | Java 21 |
| Transport | TLS 1.3 SSLServerSocket (port 8443) |
| WebSocket | Java-WebSocket 1.5.4 (port 8080) |
| Database | MongoDB Atlas (mongodb-driver-sync 5.0.0) |
| Password Hashing | Argon2id via argon2-jvm 2.11 |
| JWT | jjwt 0.12.3 |
| Crypto | BouncyCastle 1.77 |
| Logging | SLF4J + Logback |
| Build | Maven 3 + maven-shade-plugin |

### Database (MongoDB Atlas)
| Collection | Purpose |
|---|---|
| `users` | Accounts, online status, security settings |
| `messages` | Encrypted payloads (ciphertext only) |
| `conversations` | Conversation metadata |
| `sessions` | JWT hashes (never the tokens themselves) |
| `public_keys` | RSA-2048 public keys per user |

---

## 🚀 Getting Started

### Prerequisites

- **Android Studio** Hedgehog or later
- **JDK 21** (for the server)
- **Maven 3.8+**
- **MongoDB Atlas** account (free tier works)
- Android device or emulator (API 26+)

---

### 1. Clone the Repository

```bash
git clone https://github.com/yourusername/NexaChat.git
cd NexaChat
```

---

### 2. Configure the Server

Copy the example secrets file:

```bash
cp server/src/main/resources/secrets.properties.example \
   server/src/main/resources/secrets.properties
```

Edit `server/src/main/resources/secrets.properties`:

```properties
# MongoDB Atlas connection string
MONGODB_URI=mongodb+srv://<username>:<password>@<cluster>.mongodb.net/securechat_db?retryWrites=true&w=majority&appName=NexaChat

# JWT signing secret — must be at least 32 random bytes
JWT_SECRET=YourRandomSecretAtLeast256BitsLong

# TLS socket port (for Android clients)
PORT=8443

# WebSocket port (for web/browser clients)
WS_PORT=8080
```

> ⚠️ **Never commit `secrets.properties`** to Git — it's already in `.gitignore`

---

### 3. Set Up MongoDB Atlas

1. Create a free cluster at [cloud.mongodb.com](https://cloud.mongodb.com)
2. Create a database user with **Read/Write** access
3. Add your IP to the **Network Access** list (or `0.0.0.0/0` for development)
4. Get the connection string from **Connect → Drivers → Java**
5. Paste into `MONGODB_URI` in `secrets.properties`

The server auto-creates all collections and indexes on first startup.

---

### 4. Build & Run the Server

```bash
cd server
mvn package -DskipTests
java -jar target/securechat-server-1.0.0.jar
```

Expected output:
```
INFO  Server - ===========================================
INFO  Server -   SecureChat Server v1.0.0 starting...
INFO  Server - ===========================================
INFO  Server - Configuration loaded from secrets.properties
INFO  DatabaseService - Database initialized with indexes
INFO  Server - WebSocket server started on port 8080 (ws://localhost:8080)
INFO  Server - TLS server listening on port 8443 (TLS)
INFO  Server - MongoDB connected: mongodb+srv://***@cluster.mongodb.net/securechat_db
```

---

### 5. Test in the Browser (Web Client)

Open `nexachat-web/index.html` in your browser:

```bash
open nexachat-web/index.html      # macOS
xdg-open nexachat-web/index.html  # Linux
# or double-click the file in File Explorer on Windows
```

The web client auto-connects to `ws://localhost:8080`. You can:
- Register new users
- Log in / log out
- Send and receive real-time messages
- Monitor the raw JSON protocol in the log panel

---

### 6. Build & Run the Android App

1. Open the project in **Android Studio**
2. Let Gradle sync and download dependencies
3. Edit `secrets.properties` in the project root (create if missing):
   ```properties
   SERVER_HOST=10.0.2.2    # For Android emulator (points to host machine)
   SERVER_PORT=8443
   ```
   > Use your machine's actual LAN IP if running on a physical device.
4. Build → Run on an emulator or device

---

## 🔒 Security Architecture

### Cryptography

```
Password Flow:
  User inputs password
       ↓
  Client: SHA-256(password) → send to server
       ↓
  Server: Argon2id(SHA-256) → store hash
  (Never stores plaintext or raw SHA-256)

Message Flow:
  Plaintext message
       ↓
  Client: AES-256-GCM encrypt with random AES key + IV
       ↓
  Client: RSA-2048 encrypt the AES key using recipient's public key
       ↓
  Server: stores {ciphertext, encryptedAESKey, IV} — never sees plaintext
       ↓
  Recipient: RSA-2048 decrypt AES key → AES-256-GCM decrypt message
```

### Security Controls

| Control | Implementation |
|---|---|
| Transport | TLS 1.3 (SSLv3, TLS 1.0/1.1 disabled) |
| Password hashing | Argon2id — memory 64MB, 3 iter, 2 parallelism |
| JWT storage | Only SHA-256(token) stored in DB, never the token |
| SQL injection | N/A — parameterized MongoDB Filters, never string concat |
| Brute force | 5 attempts → 15 min lockout; rate limiter per IP |
| Notifications | Always shows "🔒 Encrypted message" — never decrypted content |
| Key storage | RSA private keys in Android KeyStore (hardware-backed) |

---

## 🌐 JSON Message Protocol

All messages use this envelope format over TLS/WebSocket:

```json
{
  "type": "MSG_SEND",
  "requestId": "abc123",
  "authorization": "eyJ...<JWT>",
  "payload": { ... }
}
```

### Message Types

| Type | Direction | Description |
|---|---|---|
| `AUTH_REGISTER` | Client → Server | Register new account |
| `AUTH_LOGIN` | Client → Server | Authenticate |
| `AUTH_LOGOUT` | Client → Server | End session |
| `AUTH_SUCCESS` | Server → Client | JWT + userId response |
| `AUTH_FAILURE` | Server → Client | Error + retry-after |
| `MSG_SEND` | Client → Server | Send encrypted message |
| `MSG_RECEIVED` | Server → Client | Incoming message |
| `MSG_ACK` | Both | Delivery status |
| `MSG_READ` | Client → Server | Mark as read |
| `KEY_REQUEST` | Client → Server | Get user's public key |
| `KEY_RESPONSE` | Server → Client | RSA public key PEM |
| `TYPING_START` | Client → Server | Typing indicator |
| `TYPING_STOP` | Client → Server | Typing stopped |
| `ERROR` | Server → Client | Error with code |

---

## 📸 Screenshots

### Web Test Client

| Connected & Ready | User Registered |
|---|---|
| *(Connect to server, see green status dot)* | *(Auth success with JWT + MongoDB userId)* |

The web test client connects via WebSocket and demonstrates full server functionality including auth and messaging from the browser.

---

## ⚙️ Configuration Reference

| Property | File | Default | Description |
|---|---|---|---|
| `MONGODB_URI` | `secrets.properties` | localhost | MongoDB connection string |
| `JWT_SECRET` | `secrets.properties` | *(must change)* | HS256 signing key (min 32 bytes) |
| `PORT` | `secrets.properties` | `8443` | TLS server port (Android) |
| `WS_PORT` | `secrets.properties` | `8080` | WebSocket port (browser) |
| `KEYSTORE_PASSWORD` | `secrets.properties` | `changeit` | TLS keystore password |
| `SERVER_HOST` | `secrets.properties` (root) | `10.0.2.2` | Server IP for Android app |
| `SERVER_PORT` | `secrets.properties` (root) | `8443` | Server port for Android app |

---

## 🚦 API Rate Limits

| Action | Limit | Window | Action on Exceed |
|---|---|---|---|
| Login attempts | 5 per username | 15 minutes | Account locked |
| Registration | 10 per IP | 1 hour | 429 response |
| Messages | 100 per user | 1 minute | 429 response |

---

## 🧪 Running Tests

```bash
# Server unit tests
cd server && mvn test

# Android unit tests
./gradlew test

# Android instrumentation tests (requires emulator/device)
./gradlew connectedAndroidTest
```

---

## 🤝 Contributing

1. Fork the repository
2. Create your feature branch (`git checkout -b feature/amazing-feature`)
3. Commit your changes (`git commit -m 'Add amazing feature'`)
4. Push to the branch (`git push origin feature/amazing-feature`)
5. Open a Pull Request

---

## ⚠️ Important Security Notes

> [!CAUTION]
> - **Never commit `secrets.properties`** — it contains your MongoDB credentials and JWT secret
> - **Change `JWT_SECRET`** before any deployment — the default value is not secure
> - **Use a CA-signed certificate** in production — the bundled `keystore.jks` is self-signed
> - **Restrict MongoDB Network Access** in production — don't use `0.0.0.0/0`
> - **The web client is for development/testing only** — it does not encrypt messages (that's the Android app's job)

---

## 📄 License

This project is licensed under the **MIT License** — see the [LICENSE](LICENSE) file for details.

---

<div align="center">

Built with 🔐 by **Altamish Mohammad**

*Security is not a feature — it's a foundation.*

</div>
