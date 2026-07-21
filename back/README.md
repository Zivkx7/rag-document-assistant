# Backend — RAG API

Spring Boot 3 / Java 17 / Spring AI 1.0 servis koji implementira upload i
indeksiranje PDF dokumenata i RAG chat nad njima.

## Struktura paketa

```
com.diplomski.rag
├── config          Security, OpenAPI/Swagger, async konfiguracija
├── security         JWT servis, JWT filter, UserDetailsService
├── domain           JPA entiteti (User, Role, Document, DocumentStatus)
├── repository        Spring Data JPA repozitorijumi
├── dto               Request/response objekti (auth, document, chat)
├── service           Poslovna logika (auth, upload, ingestion, chat)
├── controller         REST kontroleri
└── exception          ApiException + globalni exception handler
```

## Tok obrade dokumenta

1. `POST /api/documents` (ADMIN) prima multipart PDF, cuva ga na disk
   (`FileStorageService`) i pravi `Document` red u bazi sa statusom
   `UPLOADED`.
2. `DocumentIngestionService#ingestAsync` (izvrsava se asinhrono, `@Async`)
   cita PDF stranu-po-stranu (`PagePdfDocumentReader`), deli tekst na
   chunk-ove (`TokenTextSplitter`), obelezava svaki chunk metapodacima
   (`documentId`, `documentName`, `chunkIndex`) i upisuje ih u pgvector
   preko `VectorStore#add`. Status dokumenta prelazi u `PROCESSING` →
   `INDEXED` (ili `FAILED` uz razlog greske).
3. `POST /api/chat/ask` radi `VectorStore#similaritySearch` nad pitanjem,
   sastavlja kontekst od pronadjenih chunk-ova, salje ga LLM-u
   (`ChatClient`) kao sistemski prompt, i vraca odgovor zajedno sa listom
   izvora (`SourceReference`: dokument, indeks chunk-a, odlomak teksta).

Chunk embedding-i zive u tabeli koju automatski kreira Spring AI
(`spring.ai.vectorstore.pgvector.initialize-schema: true`) — nema
posebnog JPA entiteta za njih, vec se povezuju nazad na `Document` preko
`documentId` u metapodacima.

## Sigurnost

- Stateless JWT auth (`Authorization: Bearer <token>`), bez sesija.
- `SecurityConfig` definise pravila: `/api/auth/**` javno, upload/brisanje
  dokumenata samo `ADMIN`, citanje dokumenata i chat dostupni oba role.
- Prvi registrovan korisnik postaje `ADMIN` (bootstrap bez potrebe za
  seed skriptom); ovo je namerno pojednostavljenje za diplomski rad — u
  produkciji bi trebalo posebnu admin-provisioning proceduru.

## Konfiguracija

Sve u `src/main/resources/application.yml`, sa environment-variable
overrideima (vidi `.env.example` u rootu repozitorijuma):
`OPENAI_API_KEY`, `JWT_SECRET`, `POSTGRES_*`, `CORS_ALLOWED_ORIGINS`,
`UPLOAD_DIR`.

## Pokretanje

```
docker compose up -d          # iz root foldera, pokrece Postgres+pgvector
cd back
mvn spring-boot:run
```

Swagger UI: `http://localhost:8080/swagger-ui.html`

## Sledeci koraci

- Angular frontend (chat + admin upload ekran).
- Flyway migracije umesto `ddl-auto: update`.
- Testovi (servisni sloj + integracioni testovi sa Testcontainers za
  pgvector).
