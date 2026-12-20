package com.mcslop.tensuralotm.labyrinth;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * How one labyrinth looks, worked out from its seed alone. Four floors of 5 x 5 rooms lie above one another: a maze with a few
 * loops, where the way down is the room farthest from the way in. Under them is the Sleeper's hall.
 * Bedrock lies between the floors and around them, so the only way down is the one that opens.
 */
final class LabyrinthPlan {
    static final int GRID = 5, CELL = 12, SIZE = GRID * CELL, MAZES = 4, FLOORS = 5, HALL = 4;
    /** Height of the ground of each floor. */
    static final int[] GROUND = {200, 190, 180, 170, 152};
    /** The ladder inside its room; the pillar it hangs on stands east of it. */
    static final int LADDER_X = 9, LADDER_Z = 10;
    private static final int HIGH = 6, HALL_HIGH = 14;

    enum Kind { PLAIN, START, EXIT, TREASURE, TRAP, FALSE_DOOR }

    /** {@code east[c]}: a doorway from room c to the one east of it; {@code south[c]}: to the one south of it. */
    record Floor(int start, int exit, boolean[] east, boolean[] south, Kind[] rooms) {}

    final long seed;
    /** Where this labyrinth lies; each new one is built beside the last. */
    final int originX;
    final Floor[] floors = new Floor[MAZES];

    LabyrinthPlan(long seed, int number) {
        this.seed = seed;
        this.originX = number * 2048;
        RandomSource r = RandomSource.create(seed);
        int start = new int[]{0, GRID - 1, GRID * (GRID - 1), GRID * GRID - 1}[r.nextInt(4)];
        for (int f = 0; f < MAZES; f++) {
            floors[f] = maze(r, start, f);
            start = floors[f].exit;
        }
    }

    // ---- the maze ---------------------------------------------------------------------------------------------------
    private static Floor maze(RandomSource r, int start, int f) {
        int n = GRID * GRID;
        boolean[] east = new boolean[n], south = new boolean[n], seen = new boolean[n];
        ArrayDeque<Integer> path = new ArrayDeque<>(List.of(start));
        seen[start] = true;
        while (!path.isEmpty()) {
            int c = path.peek();
            List<Integer> next = new ArrayList<>();
            for (int o : beside(c)) if (!seen[o]) next.add(o);
            if (next.isEmpty()) {
                path.pop();
                continue;
            }
            int o = next.get(r.nextInt(next.size()));
            seen[o] = true;
            join(east, south, c, o);
            path.push(o);
        }
        int[] far = distances(start, east, south);
        int exit = 0;
        for (int c = 1; c < n; c++) if (far[c] > far[exit]) exit = c;
        for (int i = 0; i < 3; i++) {                                         // a few ways round, but none straight to the way down
            int c = r.nextInt(n), o = beside(c).get(r.nextInt(beside(c).size()));
            if (c != exit && o != exit) join(east, south, c, o);
        }
        Kind[] rooms = new Kind[n];
        Arrays.fill(rooms, Kind.PLAIN);
        rooms[start] = Kind.START;
        rooms[exit] = Kind.EXIT;
        give(r, rooms, Kind.TREASURE, 3);
        if (f == 0) give(r, rooms, Kind.TRAP, 5);
        if (f == 1) give(r, rooms, Kind.FALSE_DOOR, 4);
        return new Floor(start, exit, east, south, rooms);
    }

    private static void give(RandomSource r, Kind[] rooms, Kind kind, int times) {
        while (times > 0) {
            int c = r.nextInt(rooms.length);
            if (rooms[c] != Kind.PLAIN) continue;
            rooms[c] = kind;
            times--;
        }
    }

    private static List<Integer> beside(int c) {
        List<Integer> out = new ArrayList<>(4);
        if (c % GRID > 0) out.add(c - 1);
        if (c % GRID < GRID - 1) out.add(c + 1);
        if (c >= GRID) out.add(c - GRID);
        if (c < GRID * (GRID - 1)) out.add(c + GRID);
        return out;
    }

    private static void join(boolean[] east, boolean[] south, int a, int b) {
        int low = Math.min(a, b);
        if (Math.abs(a - b) == 1) east[low] = true;
        else south[low] = true;
    }

    /** Rooms to walk through from {@code from} to each other room; -1 where no way leads. */
    static int[] distances(int from, boolean[] east, boolean[] south) {
        int[] far = new int[GRID * GRID];
        Arrays.fill(far, -1);
        far[from] = 0;
        ArrayDeque<Integer> todo = new ArrayDeque<>(List.of(from));
        while (!todo.isEmpty()) {
            int c = todo.poll();
            for (int o : beside(c)) {
                boolean open = Math.abs(c - o) == 1 ? east[Math.min(c, o)] : south[Math.min(c, o)];
                if (!open || far[o] >= 0) continue;
                far[o] = far[c] + 1;
                todo.add(o);
            }
        }
        return far;
    }

    // ---- places -----------------------------------------------------------------------------------------------------
    BlockPos at(int floor, int room, int x, int y, int z) {
        return new BlockPos(originX + room % GRID * CELL + x, GROUND[floor] + y, room / GRID * CELL + z);
    }

    /** Where a treasure room's chest stands: above the water, where there is any. */
    BlockPos chest(int floor, int room) {
        return at(floor, room, 6, floor == 2 ? 2 : 1, 6);
    }

    /** Where the ladder comes down into a floor, at its ground. */
    BlockPos ladder(int floor) {
        return at(floor, floor == HALL ? floors[MAZES - 1].exit : floors[floor].start, LADDER_X, 0, LADDER_Z);
    }

    /** Where those who come in from outside stand. */
    BlockPos arrival(int floor) {
        return floor == HALL ? ladder(HALL).offset(-2, 1, 0) : at(floor, floors[floor].start, 3, 1, 4);
    }

    /** Where the Sleeper lies. */
    BlockPos bed() {
        return ladder(HALL).offset(18, 1, 0);
    }

    /** The floor a height belongs to, or -1. */
    static int floorAt(double y) {
        for (int f = 0; f < FLOORS; f++) if (y >= GROUND[f] - 1 && y <= GROUND[f] + (f == HALL ? HALL_HIGH : HIGH) + 2) return f;
        return -1;
    }

    /** The room a place belongs to, or -1 for none. */
    int roomAt(double x, double z) {
        int cx = (int) Math.floor((x - originX) / CELL), cz = (int) Math.floor(z / CELL);
        return cx < 0 || cz < 0 || cx >= GRID || cz >= GRID ? -1 : cx + cz * GRID;
    }

    boolean inHall(double x, double z) {
        BlockPos l = ladder(HALL);
        return x > l.getX() - 5 && x < l.getX() + 36 && Math.abs(z - l.getZ()) < 20;
    }

    // ---- blocks -----------------------------------------------------------------------------------------------------
    @FunctionalInterface
    interface Sink {
        void set(BlockPos pos, BlockState state);
    }

    /** How many slices a floor is built in. */
    static int slices(int floor) {
        return floor == HALL ? 43 : SIZE + 3;
    }

    private RandomSource grain(int x, int y, int z) {
        return RandomSource.create(seed ^ (x * 341873128712L + z * 132897987541L + y * 42317861L));
    }

    private static BlockState pick(RandomSource r, Block... of) {
        r.nextInt();
        return of[r.nextInt(of.length)].defaultBlockState();
    }

    void slice(int floor, int slice, Sink out) {
        if (floor == HALL) {
            hallSlice(slice, out);
            return;
        }
        int x = slice - 1;
        for (int z = -1; z <= SIZE + 1; z++) for (int y = -1; y <= HIGH + 2; y++) {
            BlockState s = maze(floor, x, y, z);
            if (s != null) out.set(new BlockPos(originX + x, GROUND[floor] + y, z), s);
        }
    }

    private BlockState maze(int f, int x, int y, int z) {
        if (y == -1 || y == HIGH + 2 || x == -1 || z == -1 || x == SIZE + 1 || z == SIZE + 1) return Blocks.BEDROCK.defaultBlockState();
        RandomSource r = grain(originX + x, GROUND[f] + y, z);
        if (y == 0) return ground(f, x, z, r);
        if (y == HIGH + 1) return ceiling(f, x, z, r);
        boolean lineX = x % CELL == 0, lineZ = z % CELL == 0;
        Floor floor = floors[f];
        if (!lineX && !lineZ) {
            return f == 2 && y == 1 && wet(floor, x / CELL + z / CELL * GRID) ? Blocks.WATER.defaultBlockState() : null;
        }
        boolean outer = x == 0 || z == 0 || x == SIZE || z == SIZE;
        if (!outer && lineX != lineZ) {
            int a = lineX ? x / CELL - 1 + z / CELL * GRID : x / CELL + (z / CELL - 1) * GRID, b = lineX ? a + 1 : a + GRID;
            int along = (lineX ? z : x) % CELL;
            if ((lineX ? floor.east[a] : floor.south[a]) && along >= 5 && along <= 7 && y <= 4) {
                if (f != 2 || y != 1) return null;
                if (wet(floor, a) && wet(floor, b)) return Blocks.WATER.defaultBlockState();
                return Blocks.PRISMARINE_BRICKS.defaultBlockState();                 // a sill keeps the water out of the dry rooms
            }
        }
        return wall(f, y, outer || lineX == lineZ, r);
    }

    private static boolean wet(Floor floor, int room) {
        return room != floor.start;
    }

    private static BlockState ground(int f, int x, int z, RandomSource r) {
        return switch (f) {
            case 0 -> pick(r, Blocks.COBBLED_DEEPSLATE, Blocks.COBBLED_DEEPSLATE, Blocks.MOSSY_COBBLESTONE, Blocks.COBBLESTONE, Blocks.PACKED_MUD);
            case 1 -> ((x + z) & 1) == 0 ? Blocks.SMOOTH_QUARTZ.defaultBlockState() : Blocks.POLISHED_BLACKSTONE.defaultBlockState();
            case 2 -> pick(r, Blocks.PRISMARINE_BRICKS, Blocks.PRISMARINE_BRICKS, Blocks.DARK_PRISMARINE, Blocks.MOSSY_COBBLESTONE);
            default -> pick(r, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS, Blocks.POLISHED_BLACKSTONE);
        };
    }

    private static BlockState ceiling(int f, int x, int z, RandomSource r) {
        boolean lamp = x % CELL == 6 && z % CELL == 6;
        return switch (f) {
            case 0 -> pick(r, Blocks.STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS);
            case 1 -> (lamp ? Blocks.SEA_LANTERN : Blocks.QUARTZ_BRICKS).defaultBlockState();
            case 2 -> Blocks.DARK_PRISMARINE.defaultBlockState();
            default -> Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
        };
    }

    private static BlockState wall(int f, int y, boolean solid, RandomSource r) {
        r.nextInt();
        int chance = r.nextInt(100);
        return switch (f) {
            case 0 -> y == 2 && chance < 12 ? Blocks.BONE_BLOCK.defaultBlockState()
                    : pick(r, Blocks.STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS);
            // glass between the rooms: the next one is seen long before the way into it is found
            case 1 -> solid || y == HIGH || y == 1 ? Blocks.QUARTZ_BRICKS.defaultBlockState()
                    : (chance < 25 ? Blocks.LIGHT_BLUE_STAINED_GLASS : Blocks.LIGHT_GRAY_STAINED_GLASS).defaultBlockState();
            case 2 -> y >= 2 && y <= 4 && chance < 55 ? (chance < 45 ? Blocks.BOOKSHELF : Blocks.CHISELED_BOOKSHELF).defaultBlockState()
                    : pick(r, Blocks.DARK_PRISMARINE, Blocks.DARK_PRISMARINE, Blocks.PRISMARINE_BRICKS);
            default -> solid && y >= 3 && y <= 4 && chance < 30 ? Blocks.RED_STAINED_GLASS.defaultBlockState()
                    : pick(r, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS, Blocks.GILDED_BLACKSTONE);
        };
    }

    private void hallSlice(int slice, Sink out) {
        BlockPos l = ladder(HALL);
        int x = slice - 6, last = slices(HALL) - 7;
        for (int z = -20; z <= 20; z++) for (int y = -1; y <= HALL_HIGH + 2; y++) {
            RandomSource r = grain(l.getX() + x, GROUND[HALL] + y, z);
            BlockState s = null;
            if (y == -1 || y == HALL_HIGH + 2 || x == -6 || x == last || Math.abs(z) == 20) s = Blocks.BEDROCK.defaultBlockState();
            else if (y == 0 || y == HALL_HIGH + 1 || x == -5 || x == last - 1 || Math.abs(z) == 19) {
                s = pick(r, Blocks.DEEPSLATE_TILES, Blocks.DEEPSLATE_TILES, Blocks.CRACKED_DEEPSLATE_TILES, Blocks.DEEPSLATE_BRICKS, Blocks.SCULK);
            } else if (Math.floorMod(x, 10) == 6 && Math.abs(z) == 11) {
                s = pick(r, Blocks.POLISHED_DEEPSLATE, Blocks.CHISELED_DEEPSLATE, Blocks.SCULK);
            }
            if (s != null) out.set(l.offset(x, y, z), s);
        }
    }

    /** What stands in the rooms, once the walls do. */
    void furnish(int floor, Sink out) {
        BlockPos l = ladder(floor);
        if (floor == HALL) {
            for (int y = 1; y <= HALL_HIGH; y++) out.set(l.offset(1, y, 0), Blocks.POLISHED_DEEPSLATE.defaultBlockState());
            for (int x = 6; x <= 26; x += 10) for (int z : new int[]{-10, 10}) {
                out.set(l.offset(x, 5, z), lantern(true));
                out.set(l.offset(x, 6, z), Blocks.POLISHED_DEEPSLATE.defaultBlockState());
                out.set(l.offset(x, 1, z), lantern(false));
            }
            for (int x : new int[]{-5, 5}) for (int z : new int[]{-5, 5}) out.set(bed().offset(x, 0, z), lantern(false));
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
                if (Math.abs(x) + Math.abs(z) <= 3) out.set(bed().offset(x, -1, z), Blocks.CRYING_OBSIDIAN.defaultBlockState());
            }
            return;
        }
        Floor f = floors[floor];
        RandomSource r = RandomSource.create(seed + floor * 7919L);
        for (int c = 0; c < f.rooms.length; c++) room(floor, c, f.rooms[c], r, out);
        if (floor > 0) for (int y = 1; y <= HIGH; y++) out.set(l.offset(1, y, 0), pillar(floor).defaultBlockState());
        gate(floor, f.start, out);
        if (floor == 2) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {          // a ledge, or the water would follow them down
            out.set(at(floor, f.exit, LADDER_X + x, 1, LADDER_Z + z), Blocks.PRISMARINE_BRICKS.defaultBlockState());
        }
        out.set(at(floor, f.exit, LADDER_X, floor == 2 ? 1 : 0, LADDER_Z), Blocks.CRYING_OBSIDIAN.defaultBlockState());
    }

    private static Block pillar(int f) {
        return switch (f) {
            case 0 -> Blocks.STONE_BRICKS;
            case 1 -> Blocks.QUARTZ_PILLAR;
            case 2 -> Blocks.DARK_PRISMARINE;
            case 3 -> Blocks.POLISHED_BLACKSTONE_BRICKS;
            default -> Blocks.POLISHED_DEEPSLATE;
        };
    }

    /** A doorway with the mist in it, against the north wall, beside where the passage would be. */
    private void gate(int floor, int room, Sink out) {
        gate(at(floor, room, 1, 0, 1), floor, out);
    }

    private static void gate(BlockPos corner, int floor, Sink out) {
        for (int x = 0; x <= 3; x++) for (int y = 1; y <= 4; y++) {
            boolean frame = x == 0 || x == 3 || y == 4;
            out.set(corner.offset(x, y, 0), frame ? pillar(floor).defaultBlockState() : Labyrinth.GATE.get().defaultBlockState());
        }
    }

    /** The way home, once the Sleeper is dead: where it lay. */
    void openWayHome(Sink out) {
        gate(bed().offset(-2, -1, 0), HALL, out);
    }

    private void room(int f, int c, Kind kind, RandomSource r, Sink out) {
        BlockPos o = at(f, c, 0, 0, 0);
        boolean keep = kind == Kind.EXIT || kind == Kind.START;               // room to fight and to climb
        int style = r.nextInt(3);
        switch (f) {
            case 0 -> {
                for (int[] p : new int[][]{{2, 2}, {9, 2}, {2, 9}}) {
                    if (kind == Kind.START && p[0] == 2 && p[1] == 2 || keep && r.nextBoolean()) continue;
                    if (style == 0) {                                          // coffins along the walls
                        out.set(o.offset(p[0], 1, p[1]), Blocks.POLISHED_ANDESITE.defaultBlockState());
                        out.set(o.offset(p[0] + 1, 1, p[1]), Blocks.POLISHED_ANDESITE.defaultBlockState());
                        out.set(o.offset(p[0], 2, p[1]), Blocks.POLISHED_ANDESITE_SLAB.defaultBlockState());
                        out.set(o.offset(p[0] + 1, 2, p[1]), Blocks.POLISHED_ANDESITE_SLAB.defaultBlockState());
                    } else if (style == 1) {
                        out.set(o.offset(p[0], 1, p[1]), Blocks.BONE_BLOCK.defaultBlockState());
                        out.set(o.offset(p[0], 2, p[1]), Blocks.SKELETON_SKULL.defaultBlockState());
                        out.set(o.offset(p[0] + 1, 1, p[1]), Blocks.COBWEB.defaultBlockState());
                    } else {
                        for (int y = 1; y <= HIGH; y++) out.set(o.offset(p[0], y, p[1]), Blocks.STONE_BRICKS.defaultBlockState());
                    }
                }
                if (r.nextInt(3) != 0 || keep) out.set(o.offset(6, HIGH, 6), lantern(true));
                else out.set(o.offset(3, 1, 7), candles(Blocks.CANDLE, r));
            }
            case 1 -> {
                if (keep || kind == Kind.FALSE_DOOR) break;
                for (int i = 0; i < 5; i++) {                                  // panes standing about, one behind another
                    int x = r.nextBoolean() ? 2 + r.nextInt(3) : 8 + r.nextInt(3), z = r.nextBoolean() ? 2 + r.nextInt(3) : 8 + r.nextInt(3);
                    for (int y = 1; y <= 3; y++) out.set(o.offset(x, y, z), Blocks.LIGHT_GRAY_STAINED_GLASS.defaultBlockState());
                }
            }
            case 2 -> {
                if (!keep) {
                    for (int z : new int[]{3, 9}) for (int x : new int[]{2, 3, 4, 8, 9, 10}) {
                        int high = 2 + r.nextInt(2);
                        for (int y = 1; y <= high; y++) out.set(o.offset(x, y, z), Blocks.BOOKSHELF.defaultBlockState());
                    }
                }
                if (keep || r.nextInt(3) != 0) out.set(o.offset(6, HIGH, 6), lantern(true));
            }
            default -> {
                for (int i = 1; i <= 11; i++) out.set(o.offset(6, 1, i), Blocks.RED_CARPET.defaultBlockState());
                if (!keep) {
                    for (int z = 2; z <= 10; z += 2) for (int x : new int[]{2, 3, 4, 8, 9, 10}) {
                        if (z == 6) continue;
                        out.set(o.offset(x, 1, z), Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH));
                    }
                }
                out.set(o.offset(6, HIGH, 6), lantern(true));
                for (int x : new int[]{1, 11}) for (int z : new int[]{1, 11}) {
                    if (kind != Kind.START || z == 11 && x == 1) out.set(o.offset(x, 1, z), candles(Blocks.RED_CANDLE, r));
                }
                if (kind == Kind.EXIT) ritual(o, r, out);
            }
        }
        if (kind == Kind.TREASURE) {
            out.set(chest(f, c), Blocks.CHEST.defaultBlockState());
            if (f == 2) out.set(o.offset(6, 1, 6), Blocks.PRISMARINE_BRICKS.defaultBlockState());
        } else if (kind == Kind.FALSE_DOOR) {
            gate(f, c, out);
        }
    }

    private static void ritual(BlockPos o, RandomSource r, Sink out) {
        for (int[] p : new int[][]{{4, 4}, {8, 4}, {4, 8}, {8, 8}}) out.set(o.offset(p[0], 1, p[1]), candles(Blocks.RED_CANDLE, r));
        for (int i = 3; i <= 9; i++) {
            out.set(o.offset(i, 0, 6), Blocks.REDSTONE_BLOCK.defaultBlockState());
            out.set(o.offset(6, 0, i), Blocks.REDSTONE_BLOCK.defaultBlockState());
        }
        out.set(o.offset(6, 1, 6), Blocks.WITHER_SKELETON_SKULL.defaultBlockState());
    }

    private static BlockState lantern(boolean hanging) {
        return Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, hanging);
    }

    private static BlockState candles(Block candle, RandomSource r) {
        return candle.defaultBlockState().setValue(CandleBlock.CANDLES, 1 + r.nextInt(4)).setValue(CandleBlock.LIT, true);
    }

    /** The way down into {@code floor}: the sealed stone above gives way to a ladder. */
    void openWayTo(int floor, Sink out) {
        BlockPos l = ladder(floor);
        BlockState rung = Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.WEST);
        int up = GROUND[floor - 1] - GROUND[floor] + (floor == 3 ? 1 : 0);             // up onto the archive's ledge
        for (int y = 1; y <= up; y++) out.set(l.above(y), rung);
    }
}
