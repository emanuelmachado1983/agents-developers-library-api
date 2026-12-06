# Specification: Books CRUD

## Model: Book
| Field           | Type    | Rules                                               |
|-----------------|---------|-----------------------------------------------------|
| id              | Long    | Auto-generated                                      |
| title           | String  | Required, not blank, max 200 characters             |
| author          | String  | Required, not blank, max 100 characters             |
| isbn            | String  | Required, exactly 13 digits, unique                 |
| publicationYear | Integer | Optional. If present, between 1450 and current year |
| available       | Boolean | Defaults to `true` on creation                      |

## Endpoints (base: /api/books)

| Method | Path             | Description             | Success |
|--------|------------------|-------------------------|---------|
| GET    | /api/books       | List all books          | 200     |
| GET    | /api/books/{id}  | Get a book by id        | 200     |
| POST   | /api/books       | Create a book           | 201 + Location header |
| PUT    | /api/books/{id}  | Fully update a book     | 200     |
| DELETE | /api/books/{id}  | Delete a book           | 204     |

Optional filter: `GET /api/books?author=Borges` returns only the books whose
author contains that text, case-insensitive.

## Errors
| Situation                                         | Code |
|---------------------------------------------------|------|
| Invalid data (validation rules in the table)      | 400  |
| The id does not exist (GET, PUT, DELETE)          | 404  |
| Another book already has that ISBN (POST and PUT) | 409  |

All errors return:
```json
{ "status": 404, "error": "Not Found", "message": "No book found with id 99" }
```
For 400 errors, `message` states which fields failed.

## Creation example
```http
POST /api/books
Content-Type: application/json

{ "title": "Ficciones", "author": "Jorge Luis Borges", "isbn": "9789875666474", "publicationYear": 1944 }
```
Response `201 Created`, header `Location: /api/books/1`, body with the created book
(including `id` and `available: true`).
