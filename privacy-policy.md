# Privacy

**Modification notice** This file describes data handling in the DJI Receiver fork.

The receiver processes nearby Broadcast Remote ID messages. They can contain aircraft identifiers, aircraft positions, and operator locations. Scanner access uses Bluetooth, nearby-device, and location permissions as required by Android. Receiver location can be used for map display and distance calculations.

Detection history is stored in the app’s local database. It includes a detection time, the broadcast aircraft ID and type, and the observed transport. Detailed packet CSV and RIDF capture are optional, disabled for a fresh installation, and stored in an app-specific directory when enabled. The app disables Android backup and excludes detection storage from supported device-transfer rules. Existing preferences carry across a same-signature upgrade.

The app has no detection upload service. **Export CSV** writes to the document destination selected by the user. A destination supplied by a cloud provider can transfer the export. Standard OpenStreetMap tile requests go to the tile provider and can reveal the requested map area and connection IP. Detection records are not included in the tile request.

Review or redact exports before sharing them. Please report software or documentation issues without attaching identifying telemetry.
