# MealieApp

An unofficial Android and Wear OS client for [Mealie](https://mealie.io), the self-hosted recipe manager.

- **Phone app**: a full Mealie client, covering what the web app offers:
  recipes, meal plans, shopping lists, cookbooks and organizers
  (categories, tags, tools, foods, units).
- **Wear OS app**: read-only, always on your wrist:
  - recipes (ingredients and steps)
  - the meal plan
  - shopping lists

Requires **Mealie v3 or later**.

## Project Structure

```
mobile/   # Android phone app (Jetpack Compose) — talks to the Mealie API
wear/     # Wear OS app (Compose for Wear OS) — read-only, data from the phone
shared/   # Common code: data models, Data Layer paths, color palette
```

The watch never contacts the Mealie server: the phone pushes recipes, the
meal plan and shopping lists over the Wearable Data Layer API, so the API token stays on the phone.

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for the design decisions.
