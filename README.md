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

På macOS og Linux kan du køre `sh ./mvnw test` og `sh ./mvnw spring-boot:run`. Projektet er startet, når loggen viser `Started HopCollectionApplication`. Åbn <http://localhost:8080/register> for at oprette en konto, og log ind på <http://localhost:8080/login>. Herefter kan samlingen og API-søgningen bruges. Stop serveren med Ctrl+C.

Applikationen bruger filbaseret H2 lokalt. Brugeroprettelse og sessionsbaseret login er implementeret. Hver samlingspost tilhører den indloggede bruger. Samlingsopslag, søgning, dubletkontrol, ændring og sletning begrænses på serveren til ejeren. Gamle samlingsposter fra før ejerskab bevares uden ejer, men vises ikke for nogen bruger. De overtages ikke automatisk; afklar eventuel manuel migration med gruppen. Denne udviklingsversion er ikke gennemgået til offentlig drift.

## Tests (Sprint 2)

Kør `./mvnw test` (Windows: `.\mvnw.cmd test`). JUnit-testerne dækker normalisering af ISBN/EAN, service og REST-endpoints med en særskilt H2-testdatabase i hukommelsen. CRUD, søgning, validering, dubletkontrol og CSRF ved skrivekald testes uden eksternt API. Registrering, login og logout testes også. Adskillelse mellem brugere testes med to separate logins, inklusive direkte forsøg på at ændre og slette andres poster.

## Samarbejde

- Knyt arbejdet til det relevante PB-kort. Brug GitHub Issues til kodeopgaver og fejl, der skal følges i repoet, og henvis til PB-ID.
- Opret en branch fra `main` for arbejdet, og henvis til PB-ID i pull requesten.
- Kør relevante tests og opdatér dokumentationen inden review. Et andet gruppemedlem gennemgår ændringen før merge.
- Opbevar API-nøgler i lokale miljøvariabler.
