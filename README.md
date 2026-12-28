# HOP Collection

Webbaseret Java-applikation til administration af bog- og tegneseriesamlinger med manuel dubletkontrol og opslag via Open Library API.

## Projektets funktionalitet

- Søgning efter bøger og tegneserier via titel, forfatter eller ISBN med tilgængelige metadata fra Open Library.
- Privat samling med manuel registrering, redigering, sletning, søgning og filtrering.
- Dubletkontrol i egen samling med og uden ISBN/EAN; titel/type-match er kun en mulig dublet.
- Manuel registrering, også når API-opslag ikke finder værket eller metadata mangler.
- Kamerabaseret stregkodescanning uden AI er en valgfri Could-funktion efter MVP.

`dev` er den fælles integrationsbranch. Denne version inkluderer funktionaliteten frem til PB-17. Live API-test (PB-18) og gruppereview afventer. `main` opdateres først, når gruppen har godkendt udviklingsversionen.

## Lokal udvikling

Installér JDK 21 og Git. Hvis du bruger VS Code, installér Extension Pack for Java (`vscjava.vscode-java-pack`). Maven Wrapper henter Maven og projektets afhængigheder ved første kørsel, så der kræves internetadgang.

Klon projektet og kør disse kommandoer i PowerShell:

```powershell
git clone https://github.com/Tarik2300/HOP-Collection.git
cd HOP-Collection
git switch dev
java -version
.\mvnw.cmd test
.\mvnw.cmd spring-boot:run
```

På macOS og Linux kan du køre `sh ./mvnw test` og `sh ./mvnw spring-boot:run`. Projektet er startet, når loggen viser `Started HopCollectionApplication`. Åbn <http://localhost:8080/register> for at oprette en konto, og log ind på <http://localhost:8080/login>. Herefter kan samlingen og API-søgningen bruges. Stop serveren med Ctrl+C.

Applikationen bruger filbaseret H2 lokalt. Brugeroprettelse og sessionsbaseret login er implementeret. Hver samlingspost tilhører den indloggede bruger. Samlingsopslag, søgning, dubletkontrol, ændring og sletning begrænses på serveren til ejeren. Gamle samlingsposter fra før ejerskab bevares uden ejer, men vises ikke for nogen bruger. De overtages ikke automatisk; afklar eventuel manuel migration med gruppen. Denne udviklingsversion er ikke gennemgået til offentlig drift.

## Tests (Sprint 2)

Kør `./mvnw test` (Windows: `.\mvnw.cmd test`). JUnit-testerne dækker normalisering af ISBN/EAN, service og REST-endpoints med en særskilt H2-testdatabase i hukommelsen. CRUD, søgning, validering, dubletkontrol og CSRF ved skrivekald testes uden eksternt API. Registrering, login og logout testes også. Adskillelse mellem brugere testes med to separate logins, inklusive direkte forsøg på at ændre og slette andres poster.

## Open Library API (PB-06)

Open Library Search API er valgt til proof of concept: [dokumentation](https://openlibrary.org/dev/docs/api/search). Det offentlige opslag kræver ingen API-nøgle. Google Books ([dokumentation](https://developers.google.com/books/docs/v1/using)) er et alternativ, men kræver identifikation med API-nøgle til offentlige data. Ét API er tilstrækkeligt nu.

- Log ind, åbn Home, og søg fx på `Dune` eller en tegneserietitel. Browseren kalder `GET /api/books/search?q=Dune`. BookController kalder OpenLibraryService, som henter JSON fra `https://openlibrary.org/search.json` med Spring RestClient.
- Tjenesten returnerer højst 20 resultater med værk-ID, titel, forfattere, første udgivelsesår og forside, når de findes. Manglende metadata har en enkel fallback i brugerfladen. Tom søgning giver ingen resultater.
- HTTP-fejl, ugyldigt svar og timeout giver HTTP 502; brugeren ser en fejlbesked og kan prøve igen eller registrere manuelt. Forbindelses- og læsetimeout er henholdsvis 3 og 5 sekunder.
- Kataloget kan mangle tegneserier, udgaver og metadata. Et værk-ID og en titel er ikke bevis for samme udgave. ISBN-opslag, udgavevalg og API-dubletkontrol videreudvikles i Sprint 3. Manuel registrering fungerer også uden kode og uden API.
- API-tests bruger simulerede HTTP-svar, så de ikke er afhængige af netværket. Et live-opslag afprøves separat med en almindelig titel, en tegneserie og en ukendt titel. Undgå masseopslag.

## API-søgning (PB-14)

Søg i samme felt på titel, forfatter eller ISBN. Ved en ISBN-10 eller ISBN-13-lignende værdi fjerner IsbnEan mellemrum og bindestreger, validerer kontrolcifferet og sender `isbn:<kode>` i Open Library-søgningen. Øvrige værdier, fx `1984` eller `Watchmen`, forbliver almindelige tekstsøgninger. Ugyldig ISBN giver HTTP 400 og en besked i brugerfladen. ISBN-13 skal begynde med 978 eller 979; EAN-opslag er ikke en del af PB-14.

Prøv `Dune`, `0-441-17271-7`, `9780441172719` og en ukendt titel. Resultaterne er på værkniveau med eventuelle udgaveoplysninger fra PB-15. Dubletkontrol følger PB-16. Manuel registrering er altid mulig via My Collection.

## Udgavemetadata (PB-15)

Open Library Search API returnerer værker. Via `editions` og specifikke underfelter hentes også en foreslået udgave i samme API-kald. BookDto har stadig værkets ID, titel, forfatter, første udgivelsesår og forside. Det valgfrie EditionDto indeholder udgave-ID, titel, gyldige ISBN, forlag, udgivelsesdato og forside. Oplysningerne kommer fra samme udgave, ikke fra sammenblandede værkfelter.

Ved ISBN-søgning vises udgaven kun, hvis det returnerede udgave-ISBN matcher den søgte kode (ISBN-10/13-ækvivalens). Ved titelsøgning er det en foreslået udgave, ikke et sikkert match. Manglende/ugyldige ISBN og øvrige metadata udelades. Open Library returnerer normalt én relevant udgave pr. værk; det er ikke en komplet udgaveliste. Se [Search API](https://openlibrary.org/dev/docs/api/search). Ingen ny API-nøgle, ingen nye afhængigheder, eksisterende timeout og HTTP 502-håndtering bevares.

PB-16 kontrollerer den bekræftede udgave mod egen samling, og PB-17 forudfylder den eksisterende registreringsformular. Der ændres ikke på databasemodellen i PB-15.

## Dubletkontrol fra API-resultat (PB-16)

Åbn **Check my collection / register** på et søgeresultat, vælg bog/tegneserie og bekræft titel samt valgfrie metadata. ISBN/EAN må rettes eller fjernes. Klik **Confirm and check**. Samme `POST /api/collection/duplicates` og CSRF-token som den manuelle registrering anvendes; CollectionService sammenligner kun den indloggede brugers poster. Ingen API-kald eller databaseændringer er nødvendige under kontrollen.

- Kodematch: samme normaliserede ISBN/EAN (inkl. ISBN-10/13-ækvivalens).
- Mulig dublet: normaliseret titel og type matcher; sammenlign oplysninger om udgaven.
- Intet match: gælder kun de indsendte oplysninger.
- Utilstrækkelige/ugyldige oplysninger: manglende titel/type eller ugyldig kode. API-/netværksfejl vises særskilt.

Kontrollen viser eksisterende posters titel, type, forfatter, kode, udgave og serie hvor tilgængelige. Den gemmer intet og påstår ikke, at et kodematch er en sikker identisk udgave. Fra kontrolresultatet kan du åbne en eksisterende registrering eller fortsætte til formularen (PB-17).

Frontend-test (valgfri for udviklere med Node.js): `node --test src/test/js/edition-check.test.cjs`. Spring-testen i CollectionOwnershipTest kontrollerer read-only API-kald, kodeækvivalens, ejeradskillelse og manglende/ugyldige felter.

## Registrér direkte fra API-opslag (PB-17)

Søg efter en bog eller tegneserie på Home, åbn **Check my collection / register**, vælg type, ret eventuelle udgaveoplysninger og klik **Confirm and check**.

- Ved et match kan **Open existing registration** åbne posten fra egen samling i den eksisterende redigeringsformular.
- **Register this edition** åbner My Collection med de bekræftede oplysninger forudfyldt (titel, type, forfatter, ISBN/EAN, udgave og eventuelle serieoplysninger). Manglende oplysninger står tomme og kan udfyldes manuelt.
- Metadata overføres via URL-fragmentet og fjernes fra adressen, når formularen er åbnet. Der gemmes intet, før brugeren klikker **Add to collection**. Den eksisterende servervalidering, dubletkontrol, bekræftelse og ejerafgrænsning genbruges.
- Den nye post gemmes som en manuelt bekræftet registrering. Forside og værkets første udgivelsesår vises stadig i søgningen, men gemmes ikke via formularen (de er ikke felter i den eksisterende formular). Ingen ændringer i Java-modellen, databasen eller API-kontrakten.
- Automatisk frontend-test: `node --test src/test/js/edition-check.test.cjs`. GitHub Actions har også en browser-test med simuleret søgesvar og reel lokal database, inklusive match, ændrede metadata, manglende metadata og afbrydelse.

## Samarbejde

- Knyt arbejdet til det relevante PB-kort. Brug GitHub Issues til kodeopgaver og fejl, der skal følges i repoet, og henvis til PB-ID.
- Opret en kortlivet PB-/feature-branch fra `dev`, og opret pull request tilbage til `dev`. Henvis til PB-ID. Når integrationsversionen er testet og godkendt, opret en pull request fra `dev` til `main`.
- Kør relevante tests og opdatér dokumentationen inden review. Et andet gruppemedlem gennemgår ændringen før merge. Den fælles GitHub Actions-workflow kører Maven-, frontend- og regressionstests ved push til `dev` og pull requests til `dev` og `main`.
- Opbevar API-nøgler i lokale miljøvariabler.
