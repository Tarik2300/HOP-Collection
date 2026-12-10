# HOP Collection

Webbaseret Java-applikation til administration af bog- og tegneseriesamlinger med opslag via et eksternt metadata-API (Open Library) og kodebaseret dubletkontrol i brugerens egen samling.

## Projektets funktionalitet

- Søgning efter bøger og tegneserier via titel eller ISBN, med tilgængelige metadata fra Open Library.
- Privat samling med manuel registrering, redigering, sletning, søgning og filtrering.
- Dubletkontrol via normaliseret ISBN/EAN og udgaveoplysninger i egen samling.
- Manuel registrering, når API-opslag ikke finder værket eller metadata mangler.

Titelbaseret API-søgning er implementeret på main. ISBN-opslag, udgavevalg og den fulde private samling er mål for den videre udvikling.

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

På macOS og Linux kan du køre `sh ./mvnw test` og `sh ./mvnw spring-boot:run`. Projektet er startet, når loggen viser `Started HopCollectionApplication`. Åbn <http://localhost:8080/> for den nuværende søgegrænseflade. Stop serveren med Ctrl+C.

PB-02 bruger H2 i hukommelsen ved opstart. Brugeroprettelse, projektets egen loginfunktion og filbaseret H2 hører til PB-05.

## Samarbejde

- Knyt arbejdet til det relevante PB-kort. Brug GitHub Issues til kodeopgaver og fejl, der skal følges i repoet, og henvis til PB-ID.
- Opret en branch fra `main` for arbejdet, og henvis til PB-ID i pull requesten.
- Kør relevante tests og opdatér dokumentationen inden review. Et andet gruppemedlem gennemgår ændringen før merge.
- Opbevar API-nøgler i lokale miljøvariabler.
