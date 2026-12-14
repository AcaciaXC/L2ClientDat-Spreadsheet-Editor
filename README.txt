L2ClientDat Spreadsheet Editor (Linux) - name resolution fix
==========================================================
Run on CachyOS/Linux with Liberica JDK 25:
  chmod +x run.sh
  ./run.sh

Open a DAT from its original client system directory. For newer DAT schemas
that contain MAP_INT fields, keep the matching L2GameDataName.dat in that
same directory, with exactly that filename (Linux is case-sensitive).
The original engine resolves names from that file and enums from data/enums.
Ordinary numeric fields such as object_id, weight and damage stay numeric.
Unresolved references are displayed as [<StrID:n>]; DAT saving is blocked
until the appropriate dictionary is available. Never use a dictionary from
another client version.

The original bundled L2ClientDat.jar is unchanged. The editor initializes
its configuration before decoding, including DAT_REPLACEMENT_NAMES,
DAT_REPLACEMENT_ENUMS, and encryption. Its name cache is cleared for every
open so different system directories cannot share stale lookup data.

The Open dialog remembers the last opened folder, including across restarts,
using Java Preferences. Save As and Export default to the current file's
folder. The selected structure is also remembered. Long texture, icon,
mesh, sound and effect columns are wider and have full-value hover tooltips.

Saving DAT:
- Uses the original schema and encryption profile where a matching encryptor
  is available. TXT -> DAT uses the existing v413_encdec default; mapped TXT
  data requires a compatible L2GameDataName.dat beside the TXT.
- Packs in a temporary directory, encrypts, and decodes the staged result to
  check that it matches the edited text before replacing original files.
- Updates the shared dictionary when new names are added. Save As copies the
  matching dictionary to a new folder when necessary. It refuses to overwrite
  an incompatible destination dictionary.
- Creates .bak files before first replacement of an existing DAT or dictionary.
  The initial backups are not overwritten on later saves.
- Uses the structure selected when the file was opened, not any later change
  in the structure selector. Save As filenames must match the original schema.
- Strict text verification may reject noncanonical edits (e.g. a different
  spelling or numeric format). In that case the staged file is discarded.
  Profiles without a matching encryptor can still be exported as TXT.

Testing performed using the supplied L2ClientDat-master Java sources compiled
on JDK 21 (the bundled production JAR targets a newer Java version):
- TestModel: tab-separated fields, nested values, duplicate keys, roundtrip.
- TestEngine: synthetic encrypted Weapongrp.dat built from the user's exact
  object_id=80880 record, including texture paths and enum labels; edited icon
  roundtrip, name dictionary expansion, backup creation, invalid edit rejection,
  Save As with dictionary, missing-dictionary placeholders and cache reset.
- TestChooser: Swing chooser folder retention in-session and after creating a
  new application instance (virtual X display).
No actual client DAT or matching dictionary was supplied, so test on copies
of your real files first. The production JAR was not run on JDK 25 here.

To rerun tests on JDK 25, from this directory after setting JAVA_HOME:
  mkdir -p build
  "$JAVA_HOME/bin/javac" -encoding UTF-8 -cp libs/L2ClientDat.jar -d build src/*.java tests/*.java
  "$JAVA_HOME/bin/java" -cp libs/L2ClientDat.jar:build TestModel
  "$JAVA_HOME/bin/java" -Djava.awt.headless=true -cp libs/L2ClientDat.jar:build TestEngine
  "$JAVA_HOME/bin/java" -cp libs/L2ClientDat.jar:build TestChooser

Always work on copies of game DAT files and their matching name dictionary.

v5 row management:
- Add Row appends an empty editable record using the existing field layout (no selection required). Duplicate Row copies the selected record immediately below it. Fill all required fields before saving.
- Edit the copied ID and other fields before saving. IDs are not automatically allocated or checked for uniqueness.
- Delete Row removes the selected line after confirmation.
- Raw/unstructured lines cannot be used as row templates.
- TestRows covers copying, editing, deletion and missing final newline handling.

v6 clipboard:
- Click the Line cell to select a full record, then Ctrl+C (Cmd+C on macOS).
- Select a destination cell (or Line for first field), then Ctrl+V.
- Add Row leaves focus on the table for immediate paste. Multi-line paste extends the table if necessary. Existing destination cells are overwritten.
- Clipboard format is tab-separated values, excluding generated Line and Raw record columns. Paste requires matching editable fields; invalid ranges are rejected before changes.
- TestClipboard covers the 17-field system message example, multi-row paste, empty fields and invalid ranges.

Row selection: click Line for a whole row; Ctrl+click toggles rows; Shift+click selects a range. Ctrl+C copies selected rows in table order. Ctrl+V overwrites from the destination and extends the table if needed.

V10: Save / Don't Save / Cancel confirmation on opening another file or closing the window. Failed saves block navigation.

V11: Optimisation on ini files encryption and readings
