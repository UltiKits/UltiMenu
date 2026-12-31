# Review precedents

## Modern menu redraws (#103)

- A command that opens a vanilla or third-party dialog directly needs the default
  `close-on-click: true` and no `open-menu`. A persistent menu cannot observe that
  dialog through its session and may cover it when redrawing.
- Each render snapshots the full menu on the viewer thread. Dynamic text widths and
  hint sizes affect row packing and page boundaries. Reading providers during layout
  or caching stale previews would break that contract. For costly expansions or large
  shops, use submenus as described in [Modern menus](docs/modern-menus.md).
