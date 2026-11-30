# Okeyplus — Klasik 101 Okey (Online & Akıllı Botlar)

Türkiye'de yaygın olarak oynanan klasik **101 Okey** kurallarına tam uyumlu, sunucu taraflı doğrulamalı, gerçek zamanlı çok oyunculu ve yapay zekâ botlu tam kapsamlı web/mobil oyun uygulaması.

## Mimari

- **Backend (`backend/`)**: Java 21 + Spring Boot 3.4 + WebSockets (`/ws/game`) + Spring Data JPA (H2 dosya veritabanı).
  - `com.okeyplus.engine`: Bağımsız, sunucu taraflı 101 Okey oyun motoru (`OkeyGameEngine`, `MeldValidator`, `ScoringEngine`, `BotAI`).
  - `com.okeyplus.service`: Oda yönetimi, gerçek zamanlı WebSocket yayını, bot zamanlayıcı, süre aşımı otomatik hamle, yeniden bağlanma / bot devralma, kullanıcı istatistikleri, günlük ödül, arkadaş listesi ve liderlik tablosu.
- **Frontend (`frontend/`)**: React + TypeScript + Vite + özel Vanilla CSS tasarım sistemi.
  - 2 sıralı sürükle-bırak ahşap ıstaka, canlı per puanı önizleme, 101 açma / 5 çift açma, taş işleme, masadan okey alma, anlık masa sohbeti, 3 masa teması (Zümrüt Çuha, Ceviz Ahşap, Gece Lacivert), 3 taş tasarımı (Fildişi, Ahşap, Obsidyen), Gece/Gündüz teması ve Web Audio ses efektleri.

## Çalıştırma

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
