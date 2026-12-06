package pepjebs.bunkbeds;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.ladysnake.cca.api.v3.component.ComponentV3;
import org.ladysnake.cca.api.v8.level.LevelComponentFactoryRegistry;
import org.ladysnake.cca.api.v8.level.LevelComponentInitializer;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Per-player stack of bed positions, stored on the overworld only (beds only set spawn there).
 * Server-side data: it is never synced to clients, so vanilla clients can still join.
 */
public class SpawnStackingComponent implements ComponentV3, LevelComponentInitializer {

    private final HashMap<String, List<BlockPos>> bedSpawns = new HashMap<>();

    /** The component lives on the overworld; always go through this so every dimension sees the same data. */
    public static SpawnStackingComponent get(ServerLevel anyLevel) {
        return BunkBedsMod.PLAYER_BEDS_KEY.get(anyLevel.getServer().overworld());
    }

    @Override
    public void readData(ValueInput input) {
        bedSpawns.clear();
        int size = input.getIntOr("size", 0);
        for (int i = 0; i < size; i++) {
            String name = input.getStringOr("name_" + i, "");
            int elemSize = input.getIntOr("size_" + i, 0);
            List<BlockPos> positions = new ArrayList<>();
            for (int j = 0; j < elemSize; j++) {
                String entry = input.getStringOr(i + "_elem_" + j, "");
                String[] entries = entry.split("::");
                if (entries.length != 2) continue;
                var coords = Arrays.stream(entries[1].split(",")).map(Integer::parseInt).toList();
                positions.add(new BlockPos(coords.get(0), coords.get(1), coords.get(2)));
            }
            bedSpawns.put(name, positions);
        }
    }

    @Override
    public void writeData(ValueOutput output) {
        output.putInt("size", bedSpawns.size());
        var entries = bedSpawns.entrySet().stream().toList();
        for (int i = 0; i < entries.size(); i++){
            output.putString("name_"+i, entries.get(i).getKey());
            var blocks = entries.get(i).getValue();
            output.putInt("size_"+i, blocks.size());
            for (int j  = 0; j < blocks.size(); j++) {
                var entry = blocks.get(j);
                output.putString(i+"_elem_"+j, "minecraft:overworld::"+entry.getX()+","+entry.getY()+","+entry.getZ());
            }
        }
    }

    @Override
    public void registerLevelComponentFactories(LevelComponentFactoryRegistry registry) {
        registry.registerFor(Level.OVERWORLD, BunkBedsMod.PLAYER_BEDS_KEY, level -> new SpawnStackingComponent());
    }

    public List<BlockPos> playerSpawns(String playerName) {
        return bedSpawns.get(playerName);
    }

    public void popPlayerSpawnPos(Level overworld, String playerName) {
        if (!bedSpawns.containsKey(playerName)) return;
        bedSpawns.put(playerName, pruneBedPositions(overworld, bedSpawns.get(playerName)));
    }

    public void pushPlayerSpawnPos(Level overworld, String playerName, BlockPos pos) {
        var existing = bedSpawns.get(playerName);
        if (existing == null) existing = new ArrayList<>();
        existing.remove(pos);
        existing = pruneBedPositions(overworld, existing);
        if (existing.size() >= (BunkBedsMod.CONFIG == null
                ? BunkBedsMod.DEFAULT_MAX_BED_STACK : BunkBedsMod.CONFIG.maxBunkBedStackSize)) {
            existing.remove(existing.size() - 1);
        }
        existing.add(0, pos);
        bedSpawns.put(playerName, new ArrayList<>(existing));
    }

    private List<BlockPos> pruneBedPositions(Level overworld, List<BlockPos> positions) {
        return positions.stream()
                .filter(p -> overworld.getBlockState(p).getBlock() instanceof BedBlock)
                .collect(Collectors.toCollection(ArrayList::new));
    }
}
