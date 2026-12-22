# HOP Collection

Webbaseret Java-applikation til administration af bog- og tegneseriesamlinger med manuel dubletkontrol og opslag via Open Library API.

## Lokal udvikling

Installér JDK 21 og Git. Hvis du bruger VS Code, installér Extension Pack for Java (`vscjava.vscode-java-pack`). Maven Wrapper henter Maven og projektets afhængigheder ved første kørsel, så der kræves internetadgang.

Klon projektet og kør disse kommandoer i PowerShell:

```powershell
git clone https://github.com/Tarik2300/HOP-Collection.git
cd HOP-Collection
java -version
.\mvnw.cmd test
.\mvnw.cmd spring-boot:run
```

På macOS og Linux kan du køre `sh ./mvnw test` og `sh ./mvnw spring-boot:run`. Projektet er startet, når loggen viser `Started HopCollectionApplication`. Åbn <http://localhost:8080/collection.html> for samlingsoversigten eller <http://localhost:8080/> for API-søgning. Stop serveren med Ctrl+C.

Applikationen bruger filbaseret H2 lokalt. Samlingen er foreløbig fælles; brugeroprettelse, login og ejerskab følger PB-05. Denne udviklingsversion er ikke klar til offentlig drift.

## Tests (Sprint 2)

Kør `./mvnw test` (Windows: `.\mvnw.cmd test`). JUnit-testerne dækker normalisering af ISBN/EAN, service og REST-endpoints med en særskilt H2-testdatabase i hukommelsen. CRUD, søgning, validering, dubletkontrol og CSRF ved skrivekald testes uden eksternt API. Login og adskillelse mellem brugere testes først, når PB-05 er implementeret.

## Samarbejde

- Knyt arbejdet til det relevante PB-kort. Brug GitHub Issues til kodeopgaver og fejl, der skal følges i repoet, og henvis til PB-ID.
- Opret en branch fra `main` for arbejdet, og henvis til PB-ID i pull requesten.
- Kør relevante tests og opdatér dokumentationen inden review. Et andet gruppemedlem gennemgår ændringen før merge.
- Opbevar API-nøgler i lokale miljøvariabler.
