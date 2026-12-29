# MivoraShop Deployment Guide

MivoraShop is a **Java 21 / Spring Boot 3.5.7 / Hibernate / MySQL 8** full-stack platform with static HTML/CSS/JS portals in `src/main/resources/static`.

## Important Note About Vercel
Vercel hosts **static frontends and serverless functions** (Node.js/Python/Go/Ruby). It **cannot directly run** a persistent Java Spring Boot + MySQL 8 backend.

Use a **split deployment** for production:

### 1. Deploy Backend + MySQL (Render / Railway / Fly.io / Koyeb)
This repository includes a ready-to-use `Dockerfile`.

Set these environment variables on your Java host:
- `DB_URL` — JDBC MySQL URL (e.g. `jdbc:mysql://<host>:3306/mivorashop?useSSL=true&serverTimezone=Asia/Kolkata`)
- `DB_USER` — database username
- `DB_PASS` — database password
- `APP_ADMIN_EMAIL` — initial admin email
- `APP_ADMIN_PASSWORD` — strong admin password
- `APP_JWT_SECRET` — long random signing secret
- `APP_WEBHOOK_SECRET` — payment webhook HMAC secret (optional/sandbox)
- `APP_PAYMENT_SANDBOX_ENABLED` — `false` in live production
- `APP_SAMPLE_DATA_ENABLED` — `true` (idempotent seed) or `false`

After deployment, run the migrations in `database/migrations/` if needed (Hibernate `ddl-auto=update` creates tables automatically).

### 2. Deploy Static Frontend on Vercel
1. Go to https://vercel.com/new and import `MonikaB5/Mivora_ShopPro`.
2. Vercel automatically detects `vercel.json` and publishes `src/main/resources/static`.
3. Once your Spring Boot backend URL is live (for example `https://mivorashop-api.onrender.com`), add this `rewrites` block to `vercel.json` and push:

```json
{
  "version": 2,
  "outputDirectory": "src/main/resources/static",
  "cleanUrls": false,
  "trailingSlash": false,
  "rewrites": [
    {
      "source": "/api/:path*",
      "destination": "https://mivorashop-api.onrender.com/api/:path*"
    }
  ]
}
```

### Local Development
Copy `application-local.properties` (gitignored) with your MySQL password:
```properties
spring.datasource.password=YOUR_LOCAL_MYSQL_PASSWORD
```
Or pass `DB_PASS` as an environment variable.
