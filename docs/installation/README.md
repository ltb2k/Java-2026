# Installation

Start Docker Desktop in Linux container mode and open PowerShell in the repository root. For a new installation, configure PostgreSQL in the root `.env` before starting the services. For an existing installation, keep the settings that match its database.

```powershell
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
# Configure .env before the first startup.
docker compose up -d --build
docker compose ps
Invoke-RestMethod http://localhost:5001/health
```

Wait for `postgres` and `backend` to report `healthy` and for `frontend` to be running. Open the [Web app](http://localhost:3000) and enter your role's email and current password. See the [README](../../README.md) for the three email addresses and [Windows setup guide](../../HUONG_DAN_CHAY.md) for troubleshooting.

PostgreSQL applies `database/schema.sql` and `database/seed.sql` when it initializes an empty data directory. Keep the existing `backend-java_pgdata` volume when restarting or rebuilding. For the optional Flutter client, follow the mobile instructions in the root README.
