# Library Management System

A small, in-memory library management REST API written for Java 17. It uses only JDK modules, so there are no runtime dependencies or database setup steps.

## Run

With Maven installed:

```powershell
mvn package
java --add-modules jdk.httpserver -cp target\classes com.library.LibraryApplication
```

Or compile directly with the JDK:

```powershell
$sources = Get-ChildItem src\main\java -Recurse -Filter *.java | ForEach-Object { $_.FullName }
javac --add-modules jdk.httpserver -d out $sources
java --add-modules jdk.httpserver -cp out com.library.LibraryApplication
```

The API listens on `http://localhost:8080`. Set `LIBRARY_PORT` to choose another port. Data is kept in memory and is cleared when the process stops. Events and unexpected server errors are logged with `java.util.logging`.

## API

All request and response bodies use JSON. ISBNs and patron IDs in paths must be URL-encoded when they contain reserved URL characters. Error responses have the shape `{"error":"..."}`.

| Method | Path | Purpose |
| --- | --- | --- |
| `GET` | `/api/books` | List books; optionally filter with `title`, `author`, and/or exact `isbn` query parameters |
| `POST` | `/api/books` | Add a book |
| `GET` | `/api/books/{isbn}` | Get a book |
| `PUT` | `/api/books/{isbn}` | Update title, author, and publication year |
| `DELETE` | `/api/books/{isbn}` | Remove an available book |
| `GET` | `/api/patrons` | List patrons |
| `POST` | `/api/patrons` | Add a patron |
| `GET` | `/api/patrons/{id}` | Get a patron |
| `PUT` | `/api/patrons/{id}` | Update a patron's name and email |
| `GET` | `/api/patrons/{id}/history` | Get a patron's completed and active loans |
| `POST` | `/api/loans` | Check out a book |
| `POST` | `/api/returns` | Return a checked-out book |
| `GET` | `/api/inventory` | Get available and borrowed book counts and lists |

Example requests:

```powershell
Invoke-RestMethod -Method Post http://localhost:8080/api/books `
  -ContentType 'application/json' `
  -Body '{"title":"Dune","author":"Frank Herbert","isbn":"9780441172719","publicationYear":1965}'

Invoke-RestMethod -Method Post http://localhost:8080/api/patrons `
  -ContentType 'application/json' `
  -Body '{"name":"Alex Reader","email":"alex@example.com"}'

Invoke-RestMethod -Method Get 'http://localhost:8080/api/books?title=dune'
```

Checkout and return calls use `{"patronId":"...","isbn":"..."}`. Successful creation and checkout return `201`; invalid input returns `400`, missing resources `404`, conflicting operations `409`, and oversized request bodies `413`.

## Design

- `Book`, `Patron`, and `Loan` are immutable domain records with validation at construction.
- `LibraryService` owns the in-memory inventory and lending rules; `LibraryApi` maps HTTP/JSON requests to service calls.
- `BookFactory` applies the Factory pattern for validated book creation.
- `LibraryEventPublisher` and `LibraryEventListener` implement the Observer pattern. The application subscribes a logging listener to inventory, patron, checkout, and return events.
- Java collections (`Map` and `List`) store the inventory, members, and borrowing history. Service operations are synchronized to keep state transitions atomic for concurrent API calls.

### Class diagram

```mermaid
classDiagram
    class LibraryApplication
    class LibraryApi
    class LibraryService
    class BookFactory
    class Book
    class Patron
    class Loan
    class LibraryEventPublisher
    class LibraryEventListener
    class LibraryEvent

    LibraryApplication --> LibraryApi : starts HTTP server
    LibraryApplication --> LibraryService : configures
    LibraryApi --> LibraryService : invokes
    LibraryService --> BookFactory : creates books
    LibraryService *-- Book : inventory
    LibraryService *-- Patron : members
    LibraryService *-- Loan : borrowing history
    LibraryService --> LibraryEventPublisher : publishes
    LibraryEventPublisher o--> LibraryEventListener : notifies
    LibraryEventPublisher --> LibraryEvent : publishes
```

## Verify

Run the focused service test with the JDK:

```powershell
$sources = Get-ChildItem src\main\java -Recurse -Filter *.java | ForEach-Object { $_.FullName }
javac --add-modules jdk.httpserver -d out $sources
javac --add-modules jdk.httpserver -cp out -d out src\test\java\com\library\LibraryServiceTest.java
java --add-modules jdk.httpserver -cp out com.library.LibraryServiceTest
```
