# Okeyplus — Klasik 101 Okey (Spring Boot + React + WebSocket)

Türkiye'de yaygın olarak oynanan klasik **101 Okey** kurallarına tam uyumlu, sunucu taraflı doğrulamalı, gerçek zamanlı çok oyunculu ve yapay zekâ botlu tam kapsamlı 101 Okey uygulaması.

[![Deploy to Render](https://render.com/images/deploy-to-render-button.svg)](https://render.com/deploy?repo=https://github.com/yusatrn/Okeyplus)

## Mimari

- **Backend (`backend/`)**: Java 21 + Spring Boot 3.4 + WebSockets (`/ws/game`) + Spring Data JPA (H2 veritabanı).
  - `com.okeyplus.engine`: Bağımsız, sunucu taraflı 101 Okey oyun motoru (`OkeyGameEngine`, `MeldValidator`, `ScoringEngine`, `BotAI`).
  - `com.okeyplus.service`: Gerçek zamanlı WebSocket oda yönetimi, akıllı botlar (Kolay / Orta / Zor), 45 sn tur sayacı ve süre aşımı hamlesi, bağlantı kopunca bot devralma & yeniden bağlanma, günlük ödüller, arkadaş listesi, maç geçmişi ve liderlik tablosu.
- **Frontend (`frontend/`)**: React + TypeScript + Vite + Vanilla CSS (**101 Okey Plus** tasarımı).
  - Kraliyet mavisi masa, 4 yönlü oyuncu yerleşimi (sağdan sola gerçek 101 Okey tur sırası), 3 bölmeli lacivert ızgara tahta (`101 PLUS` perler + orta kontrol/gösterge/çekme şeridi + sağ `ÇİFTLER` alanı).
  - 2×16 (32 yuvalı) ahşap ıstaka, taşmasız boşluklu `SERİ DİZ` / `ÇİFT DİZ` / `Grup Diz`, boş yuvaya sürükle-bırak ve sağ alt köşeye sürükleyerek taş atma.
- **Tek Container Deploy (`Dockerfile` + `render.yaml`)**: React üretim derlemesi doğrudan Spring Boot JAR içine gömülerek tek sunucudan servis edilir (`/`, `/api/**`, `/ws/game`).

## Ücretsiz Bulut Yayını (Render — 1 Tıkla)

Yukarıdaki **Deploy to Render** butonuna tıklayın (veya `https://render.com/deploy?repo=https://github.com/yusatrn/Okeyplus` adresini açın). `render.yaml` otomatik olarak `Dockerfile` üzerinden hem React arayüzünü hem Spring Boot + WebSocket sunucusunu ücretsiz planda canlıya alır.

## Yerel Geliştirme

### 1. Backend (Port 8080)
```bash
cd backend
mvn test
mvn spring-boot:run
```

### 2. Frontend (Port 5173)
```bash
cd frontend
npm install
npm run dev
```
Tarayıcıdan `http://localhost:5173` adresini açın.
