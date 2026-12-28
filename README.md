# HOP Collection

Webbaseret Java-applikation til administration af bog- og tegneseriesamlinger med manuel dubletkontrol og opslag via Open Library API.

## Projektets funktionalitet

- Søgning efter bøger og tegneserier via titel, forfatter eller ISBN med tilgængelige metadata fra Open Library.
- Privat samling med manuel registrering, redigering, sletning, søgning og filtrering.
- Dubletkontrol i egen samling med og uden ISBN/EAN; titel/type-match er kun en mulig dublet.
- Manuel registrering, også når API-opslag ikke finder værket eller metadata mangler.
- Kamerabaseret stregkodescanning uden AI er en valgfri Could-funktion efter MVP.

`dev` er den fælles integrationsbranch. Denne version inkluderer funktionaliteten frem til PB-17 og API-testen (PB-18). Gruppereview afventer. `main` opdateres først, når gruppen har godkendt udviklingsversionen.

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
- Den nye post gemmes som en manuelt bekræftet registrering. Forside og værkets første udgivelsesår vises stadig i søgningen, men gemmes ikke via formularen (de er ikke felter i den eksisterende formular). Den bekræftede formular bruger samme `POST /api/collection/manual` som manuel registrering. Den tidligere direkte registreringsvej (`POST /api/collection`) er fjernet, da brugerfladen ikke længere benytter den. Eksisterende API-poster kan stadig vises, redigeres og fjernes; databasemodellen er uændret.
- Automatisk frontend-test: `node --test src/test/js/edition-check.test.cjs`. GitHub Actions har også en browser-test med simuleret søgesvar og reel lokal database, inklusive match, ændrede metadata, manglende metadata og afbrydelse.

## API-test og begrænsninger (PB-18)

**28. december 2026 – live-stikprøve.** Seks sekventielle opslag gennem den faktiske OpenLibraryService på GitHub Actions, uden simuleret API-svar. Målt tid er servicen inkl. HTTP og mapping, ikke browserens rendering. Maks. 20 resultater pr. opslag.

| Opslag | Resultater | Uden ISBN i udgaven | Uden forfatter | Uden forside (værk og udgave) | Svartid |
| --- | ---: | ---: | ---: | ---: | ---: |
| Dune Frank Herbert | 20 | 1 | 0 | 1 | 3.970 ms |
| Watchmen Alan Moore | 20 | 0 | 1 | 11 | 1.857 ms |
| Pride and Prejudice Jane Austen | 20 | 7 | 0 | 6 | 4.387 ms |
| ISBN-13 9780441172719 | 1 | 0 | 0 | 0 | 75 ms |
| ISBN-10 0441172717 | 1 | 0 | 0 | 0 | 191 ms |
| zzzxxyhopunknownwork20261228 | 0 | 0 | 0 | 0 | 137 ms |

Alle seks opslag svarede; gennemsnit ca. 1,77 sekunder (75–4.387 ms). De tre titelsøgninger fandt det ønskede værk blandt resultaterne; de returnerede også relaterede værker/udgaver (fx Dune Messiah). Titel/forfatter-match i loggen er en simpel tekstindikator, ikke en valideret præcisionsmåling. ISBN-opslagene returnerede samme udgave (/books/OL24981555M) med flere ISBN-koder, herunder den søgte ISBN-10/13-pair. Det er ikke bevis for samme fysiske udgave. Den ukendte søgning gav 0 resultater. Der var 8 resultater uden udgave-ISBN på tværs af de tre titelsøgninger; tegneserien havde 11 resultater uden forside. Stikprøven er ikke repræsentativ for katalogets samlede dækning eller fejlrate.

**Automatiske tests.** 69 almindelige Maven-tests bestod (én valgfri live-test springes over som standard), 10 frontend-tests bestod, og HTTP-, H2-genstart og Chromium-regression bestod. Live-testen bestod særskilt. Mock-tests dækker manglende metadata, flere udgaver, delte ISBN-koder, ISBN-10/13, ugyldig ISBN (400), tomme resultater, API-fejl/timeout (502) og ejerafgrænsning. Manuel registrering uden kode og bekræftelse af mulige dubletter er fortsat nødvendige.

**Drift og begrænsninger.** Open Library tilbyder gratis offentlig lavvolumen-søgning uden API-nøgle; der er ingen API-udgift for denne stikprøve. Standardgrænsen er 1 forespørgsel/sekund og 3 med korrekt identificeret User-Agent og kontaktoplysning. Undgå masseopslag; ved regelmæssig brug bør gruppen registrere/identificere applikationen og overveje caching. Search API returnerer normalt én relevant udgave pr. værk, ikke en komplet udgaveliste. Katalogdata kan være mangelfulde, fejlklassificerede eller sammenblandede, så systemet må ikke afgøre udgaveidentitet alene ud fra titel eller kode.

**Gentagelse.** Normal CI er uafhængig af netværket. Kør den valgfri test i PowerShell:

```powershell
$env:HOP_LIVE_API_TEST = "true"
.\mvnw.cmd "-Dtest=OpenLibraryLiveTest" test
Remove-Item Env:HOP_LIVE_API_TEST
```

GitHub Actions kører også live-testen ved manuel workflow-kørsel eller en PR med `[live-api]` i titlen. Live-testen må ikke blokere den normale regression ved katalog- eller netværksfejl. Se [testkørsel 28/12](https://github.com/Tarik2300/HOP-Collection/actions/runs/52216726887), [Open Library API-vilkår og grænser](https://openlibrary.org/developers/api) og [Search API](https://openlibrary.org/dev/docs/api/search).

## Sikkerhed og dataflow (PB-21)

- Browseren sender login, registrering og samlingsdata til den lokale Spring Boot-applikation. Spring Security kræver login, beskytter skrivekald med CSRF og bruger sessionscookies. BCrypt gemmer kun password-hash i H2. Serveren afgrænser samlingsdata til den indloggede ejer.
- En aktiv bogsøgning går fra browseren til BookController og derfra til OpenLibraryService. Kun søgeordet (titel, forfatter eller ISBN) og de faste søgeparametre sendes til Open Library. Ingen brugernavne, adgangskoder, sessionscookies eller samlingsposter sendes med metadata-opslaget. Resultater returneres til browseren; registrering i egen samling sker separat og lokalt efter bekræftelse.
- Forsider hentes direkte af browseren fra deres billed-URL, uden Referer-header; billedserveren kan stadig se IP-adresse og hvilket billede der hentes. Søg ikke efter personlige oplysninger.
- Søgeinput er begrænset til 200 tegn, kontroltegn afvises, og ISBN/EAN kontrolleres. API-fejl og timeout giver en generel fejlbesked, så manuel registrering stadig kan bruges. Timeout er 3 sek. for forbindelse og 5 sek. for læsning.
- Open Library kræver ingen API-nøgle. Lokale .env-filer og H2-data er Git-ignoreret; eventuelle fremtidige nøgler hentes fra miljøvariabler. SQL-logning er slået fra, og applikationen logger ikke adgangskoder eller API-nøgler. H2-konsollen er deaktiveret, og serveren lytter lokalt på 127.0.0.1. Offentlig hosting kræver særskilt gennemgang af bl.a. HTTPS, database og driftskonfiguration.

Eksisterende regressionstests dækker CSRF, adgangskontrol, adskillelse mellem brugere, BCrypt, ISBN/EAN, ugyldigt input og API-fejl/timeout. BookControllerTest dækker også længdegrænse og kontroltegn uden netværkskald.

## Samarbejde

- Knyt arbejdet til det relevante PB-kort. Brug GitHub Issues til kodeopgaver og fejl, der skal følges i repoet, og henvis til PB-ID.
- Opret en kortlivet PB-/feature-branch fra `dev`, og opret pull request tilbage til `dev`. Henvis til PB-ID. Når integrationsversionen er testet og godkendt, opret en pull request fra `dev` til `main`.
- Kør relevante tests og opdatér dokumentationen inden review. Et andet gruppemedlem gennemgår ændringen før merge. Den fælles GitHub Actions-workflow kører Maven-, frontend- og regressionstests ved push til `dev` og pull requests til `dev` og `main`.
- Opbevar API-nøgler i lokale miljøvariabler.

## Responsivt design (PB-20)

Den eksisterende brugerflade bruger almindelig HTML, CSS og JavaScript. Alle fire sider (Home, My Collection, login og registrering) deler stylesheetet `style.css`. CSS Grid tilpasser antallet af bogkort efter den tilgængelige bredde. Flexbox og en enkel media query ved 600 px placerer navigation, søgning og filtre på flere linjer på små skærme. Formularfelter og knapper har større trykflader, og `:focus-visible` markerer elementer ved tastaturbetjening. Søgefeltet har også et tilgængeligt navn.

Browserregressionen kontrollerer 320, 390, 768 og 1280 px, at siderne ikke har vandret overflow, at kortgitteret skifter kolonner, og at søgning og udgavevisning kan betjenes med tastaturet. API-svaret simuleres i testen, så visuel regression ikke afhænger af Open Library. Den manuelle brugertest med rigtige brugere følger i PB-22.
