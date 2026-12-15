package lagfinder.client;

import java.util.Locale;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;

import lagfinder.Dims;
import lagfinder.core.Category;
import lagfinder.core.Describer;
import lagfinder.core.ModResolver;
import lagfinder.core.Node;

public final class ClientDescriber extends Describer {

    public enum Task {
        REBUILD("Rebuild section"),
        SCHEDULE("Schedule section rebuild"),
        UPLOAD("Upload chunk meshes"),
        PREPARE("Embeddium", "Prepare section data"),
        UPDATE_CHUNKS("Embeddium", "Update chunks"),
        UPLOAD_CHUNKS("Embeddium", "Upload chunk meshes"),
        LIGHT_QUEUE("Apply queued light updates"),
        LIGHT_ENGINE("Recalculate lighting");

        private final String mod, name;

        Task(String name) {
            this(ModResolver.MINECRAFT, name);
        }

        Task(String mod, String name) {
            this.mod = mod;
            this.name = name;
        }
    }

    @Override
    public void describe(Node leaf) {
        if (!(leaf.key instanceof Task task)) {
            super.describe(leaf);
            return;
        }
        leaf.mod = task.mod;
        leaf.typeKey = task;
        leaf.name = task.name;
        leaf.translationKey = "lagfinder.frame." + task.name().toLowerCase(Locale.ROOT);
        if (leaf.live instanceof Level level) {
            leaf.dim = Dims.id(level);
        }
    }

    @Override
    public boolean isGone(Object thing) {
        return thing instanceof Level ? thing != Minecraft.getInstance().level : super.isGone(thing);
    }

    @Override
    public boolean expects(Category category) {
        return category == Category.EVENTS;
    }

    @Override
    public Map<Integer, String> dimensionNames() {
        Level level = Minecraft.getInstance().level;
        return level == null ? Map.of() : Map.of(Dims.id(level), Dims.name(level));
    }
}
