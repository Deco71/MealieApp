# MealieApp

An unofficial Android and Wear OS client for [Mealie](https://mealie.io), the self-hosted recipe manager.

- **Phone app**: a full Mealie client, covering what the web app offers:
  recipes, meal plans, shopping lists, cookbooks and organizers
  (categories, tags, tools, foods, units).
- **Wear OS app**: always on your wrist, read-only except for ticks:
  - the meal plan
  - recipes, step by step, opened from the meal plan or sent from the phone
  - the shopping list, with items to tick off

Requires **Mealie v3 or later**, a phone with **Android 12 or later** and, for the
watch app, **Wear OS 4 or later**.

## Project Structure

```
mobile/   # Android phone app (Jetpack Compose) — talks to the Mealie API
wear/     # Wear OS app (Compose for Wear OS) — data through the phone
shared/   # Common code: data models, Data Layer paths, color palette
```

By default the watch reaches Mealie through the phone, which relays its
requests over the Wearable Data Layer API, so the API token stays on the phone
and servers behind a VPN work. An opt-in hybrid mode also lets the watch call
the server directly when it can reach it: it is in the phone app's settings,
under *Watch*, and keeps an encrypted copy of the token on the watch.

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for the design decisions.

How the code works, page by page, is in the maintainer book in `doc/`. To read it,
run `python3 -I doc/tools/serve.py` and open <http://localhost:8769/doc/>.

## Credits

- [Mealie](https://github.com/mealie-recipes/mealie) (AGPL-3.0): this is an
  unofficial client. The app's colors come from Mealie's default theme.
- App icon: Mealie's logo, the "silverware-variant" icon from
  [Material Design Icons](https://pictogrammers.com/library/mdi/) by
  Pictogrammers, under the Apache License 2.0.

## License

MIT, see [LICENSE](LICENSE). The app icon keeps its own Apache License 2.0
(see Credits).
