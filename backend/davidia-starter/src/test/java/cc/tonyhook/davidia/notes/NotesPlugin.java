package cc.tonyhook.davidia.notes;

import cc.tonyhook.davidia.core.plugin.BusinessPlugin;
import cc.tonyhook.davidia.core.plugin.PluginDescriptor;

public class NotesPlugin implements BusinessPlugin {
    @Override
    public PluginDescriptor descriptor() {
        return new PluginDescriptor("notes", "Notes", "1");
    }
}
