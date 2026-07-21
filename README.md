# Diplomski rad — Semanticka pretraga i odgovaranje na pitanja nad dokumentima (RAG)

Web aplikacija koja omogucava upload PDF dokumenata, njihovo automatsko
parsiranje i indeksiranje (embedding + pgvector), i chat interfejs u kom
korisnik postavlja pitanja i dobija odgovor generisan od strane LLM-a, sa
navedenim izvorima (dokument + deo teksta).

## Arhitektura

- **Backend**: Spring Boot 3 (Java 17) + Spring AI — REST API, JWT
  autentifikacija (role `ADMIN`, `USER`), parsiranje i chunking PDF-a,
  RAG upiti nad pgvector bazom.
- **Baza**: PostgreSQL + [pgvector](https://github.com/pgvector/pgvector)
  ekstenzija, pokrenuta u Dockeru.
- **Frontend**: Angular (standalone komponente) — chat interfejs, admin
  panel za upload dokumenata.
- **LLM/Embeddings**: OpenAI (`gpt-4o-mini` za odgovore,
  `text-embedding-3-small` za embedding), preko Spring AI apstrakcije.

```
Diplomski/
├── back/     Spring Boot backend
├── front/    Angular frontend
├── docker-compose.yml   Postgres + pgvector
└── .env.example
```

## Pokretanje (development)

1. Kopirati `.env.example` u `.env` i popuniti `OPENAI_API_KEY` i `JWT_SECRET`.
2. Podici bazu:
   ```
   docker compose up -d
   ```
3. Pokrenuti backend (iz `back/`, potreban Maven 3.9+ i JDK 17):
   ```
   mvn spring-boot:run
   ```
   Environment promenljive iz `.env` treba da budu dostupne procesu (npr.
   preko IDE run konfiguracije ili `export $(cat ../.env | xargs)` na
   Unix-u / odgovarajuceg ekvivalenta na Windows-u).
4. Swagger UI: `http://localhost:8080/swagger-ui.html`

Prvi registrovani korisnik (`POST /api/auth/register`) automatski dobija
rolu `ADMIN`; svi naredni dobijaju `USER`.

Frontend (Angular) dolazi u sledecoj iteraciji.

## Backend — pregled API-ja

| Endpoint | Rola | Opis |
|---|---|---|
| `POST /api/auth/register` | javno | registracija |
| `POST /api/auth/login` | javno | prijava, vraca JWT |
| `POST /api/documents` | ADMIN | upload PDF dokumenta (multipart, polje `file`) |
| `GET /api/documents` | ADMIN, USER | lista dokumenata i status indeksiranja |
| `DELETE /api/documents/{id}` | ADMIN | brisanje dokumenta i njegovih embedding-a |
| `POST /api/chat/ask` | ADMIN, USER | postavljanje pitanja, RAG odgovor sa izvorima |

Detalji backend implementacije: [back/README.md](back/README.md).
