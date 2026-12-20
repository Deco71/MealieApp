# MealieApp

An unofficial Android and Wear OS client for [Mealie](https://mealie.io), the self-hosted recipe manager.

- **Phone app**: view and edit your Mealie meal plan.
- **Wear OS app**: read-only view of the meal plan, synced from the phone.

## Project Structure

```
mobile/   # Android phone app (Jetpack Compose) — talks to the Mealie API
wear/     # Wear OS app (Compose for Wear OS) — read-only, data from the phone
shared/   # Common code: data models, Data Layer paths, color palette
```

The watch never contacts the Mealie server: the phone pushes the meal plan
over the Wearable Data Layer API, so the API token stays on the phone.
