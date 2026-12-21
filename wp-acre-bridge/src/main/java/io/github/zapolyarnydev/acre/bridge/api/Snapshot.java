package io.github.zapolyarnydev.acre.bridge.api;

import static io.github.zapolyarnydev.acre.bridge.api.Channel.MISSING;

import java.util.*;

public final class Snapshot {
    private final WorldApi owner;
    private final Region area;
    private final List<Raster> channels;

    Snapshot(WorldApi owner, Region area, Mask mask, List<Channel> fields) {
        this.owner = owner;
        this.area = area;
        if ((long) area.cells() * fields.size() > 33_554_432L)
            throw new IllegalArgumentException("Use a smaller snapshot region");
        channels =
                fields.stream()
                        .map(field -> Raster.capture(owner.dimension(), area, field, mask))
                        .toList();
    }

    public Region bounds() {
        return area;
    }

    public double height(int x, int z) {
        int raw = channels.get(0).get(x, z);
        if (raw == MISSING) throw new IllegalArgumentException("Outside snapshot");
        return owner.dimension().getMinHeight() + raw / 256.0;
    }

    public Map<String, Long> diff() {
        return compare(
                new Snapshot(
                        owner, area, Mask.ALL, channels.stream().map(Raster::channel).toList()));
    }

    public Map<String, Long> compare(Snapshot other) {
        if (!area.equals(other.area))
            throw new IllegalArgumentException("Mismatched snapshot bounds");
        var differences = new LinkedHashMap<String, Long>();
        for (Raster saved : channels) {
            String key = saved.channel().id();
            Raster current =
                    other.channels.stream()
                            .filter(r -> r.channel().id().equals(key))
                            .findFirst()
                            .orElseThrow(
                                    () -> new IllegalArgumentException("Missing channel " + key));
            long count = 0;
            for (int i = 0; i < saved.data().length; i++)
                if (saved.data()[i] != MISSING && current.data()[i] != saved.data()[i]) count++;
            differences.put(key, count);
        }
        return differences;
    }

    public void restore() {
        var changes = new ArrayList<Change>();
        for (Raster saved : channels) {
            Raster current = Raster.capture(owner.dimension(), area, saved.channel(), Mask.ALL);
            int[] next = current.data().clone();
            for (int i = 0; i < next.length; i++)
                if (saved.data()[i] != MISSING) next[i] = saved.data()[i];
            changes.add(new Change(current, next));
        }
        owner.apply(changes);
    }
}
