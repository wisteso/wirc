# Network logos

Source art for the logos shown on the server rail. The app doesn't use these files directly: it ships
96 px copies in `src/main/resources/com/wisteso/wirc/networks/`, made by `tools/MakeNetworkIcons.java`.

## Adding or updating a logo

1. Put the logo here as a PNG with a transparent background, named after the network in lower case
   (`oftc.png`). Any size works; a few hundred pixels is plenty. Centring doesn't need to be exact:
   the tool trims the empty space and centres the logo on its outline.
2. From the repository root, regenerate the icons:

   ```
   java tools/MakeNetworkIcons.java art/servers src/main/resources/com/wisteso/wirc/networks preview.png
   ```

   The last argument is optional. It writes a mock rail (each logo as a circle and as the selected
   rounded square, at 48 and 72 px) so you can check the result. Don't commit `preview.png`.
3. Add the network's domain to `NetworkIcons.KNOWN`
   (`src/main/java/com/wisteso/wirc/ui/theme/NetworkIcons.java`), e.g.
   `new Known("oftc.net", "oftc")`. Any server under that domain (`irc.oftc.net`) then gets the logo.
4. Add the host to `NetworkIconsTest` and run `mvn test`.

## How the icons are fitted

Each logo is scaled so its farthest visible pixel stays within 49% of the icon's width from the
centre (so it fits the round node) and its longer side is at most 86% of the icon. Round logos end
up filling the node; wide ones fit inside the circle without their corners being cut off. Change
the two numbers by passing them after the preview file: `... preview.png 0.49 0.86`.

The output is 96×96, twice the 48 px node, which keeps logos sharp up to 200% display scaling.

## Current logos

| File          | Network     | Matches            |
|---------------|-------------|--------------------|
| chatlife.png  | ChatLife    | `*.chatlife.net`   |
| freenode.png  | freenode    | `*.freenode.net`   |
| hybridirc.png | Hybrid IRC  | `*.hybridirc.com`  |
| libera.png    | Libera.Chat | `*.libera.chat`    |
| skychatz.png  | SkyChatz    | `*.skychatz.org`   |
| undernet.png  | Undernet    | `*.undernet.org`   |
