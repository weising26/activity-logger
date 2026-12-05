"""One button per preset: pressing it logs that preset on the phone."""

from __future__ import annotations

from homeassistant.components.button import ButtonEntity
from homeassistant.config_entries import ConfigEntry
from homeassistant.core import HomeAssistant
from homeassistant.helpers import device_registry as dr
from homeassistant.helpers import entity_registry as er
from homeassistant.helpers.device_registry import DeviceInfo
from homeassistant.helpers.entity_platform import AddEntitiesCallback

from .const import CONF_PHONE_DEVICE_ID, CONF_PRESETS, DOMAIN
from .phone import async_log_preset, button_name


async def async_setup_entry(
    hass: HomeAssistant, entry: ConfigEntry, async_add_entities: AddEntitiesCallback
) -> None:
    """Add a button for each preset, and drop buttons for presets that were removed."""
    presets: list[str] = entry.options.get(CONF_PRESETS, [])
    buttons = [PresetButton(entry, number, name) for number, name in enumerate(presets, start=1)]

    wanted = {button.unique_id for button in buttons}
    registry = er.async_get(hass)
    for old in er.async_entries_for_config_entry(registry, entry.entry_id):
        if old.unique_id not in wanted:
            registry.async_remove(old.entity_id)

    async_add_entities(buttons)


class PresetButton(ButtonEntity):
    """Logs one preset, numbered as in the app (#1 is the first)."""

    _attr_has_entity_name = True
    _attr_icon = "mdi:run"

    def __init__(self, entry: ConfigEntry, number: int, name: str) -> None:
        self._entry = entry
        self._number = number
        self._attr_name = button_name(number, name)
        self._attr_unique_id = f"{entry.entry_id}_preset_{number}"
        self._attr_device_info = DeviceInfo(
            identifiers={(DOMAIN, entry.entry_id)},
            name=entry.title,
            manufacturer="Activity Logger",
            model="Android app",
        )

    async def async_added_to_hass(self) -> None:
        """Show this device as connected through the phone it runs on."""
        devices = dr.async_get(self.hass)
        phone = devices.async_get(self._entry.data[CONF_PHONE_DEVICE_ID])
        entity = er.async_get(self.hass).async_get(self.entity_id)
        if phone is None or entity is None or entity.device_id is None:
            return
        device = devices.async_get(entity.device_id)
        if device is not None and device.via_device_id != phone.id:
            devices.async_update_device(device.id, via_device_id=phone.id)

    async def async_press(self) -> None:
        await async_log_preset(self.hass, self._entry, self._number)
