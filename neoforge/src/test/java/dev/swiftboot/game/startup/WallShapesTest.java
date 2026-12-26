package dev.swiftboot.game.startup;

import static dev.swiftboot.TestUtil.check;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.fml.loading.LoadingModList;

public final class WallShapesTest {
    public static void main(String[] args) throws Exception {
        LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        Method makeShapes = WallBlock.class.getDeclaredMethod("makeShapes", float.class, float.class, float.class, float.class, float.class, float.class);
        makeShapes.setAccessible(true);
        Random random = new Random(5);
        List<Block> walls = List.of(Blocks.COBBLESTONE_WALL, Blocks.BRICK_WALL, Blocks.TUFF_WALL);
        // vanilla's two sizes and some random ones
        List<float[]> sizes = new ArrayList<>(List.of(new float[]{4, 3, 16, 0, 14, 16}, new float[]{4, 3, 24, 0, 24, 24}));
        for (int i = 0; i < 10; i++) {
            sizes.add(new float[]{1 + random.nextInt(8), 1 + random.nextInt(8), 8 + random.nextInt(16),
                random.nextInt(4), 5 + random.nextInt(10), 15 + random.nextInt(9)});
        }
        for (float[] size : sizes) {
            WallShapes.Dimensions dimensions = new WallShapes.Dimensions(size[0], size[1], size[2], size[3], size[4], size[5]);
            for (Block wall : walls) {
                Map<BlockState, VoxelShape> original = invoke(makeShapes, wall, size);
                Map<BlockState, VoxelShape> reused = WallShapes.get(dimensions, wall.defaultBlockState());
                if (wall == walls.getFirst()) {
                    check(reused == null, "found shapes of unknown dimensions");
                    WallShapes.add(dimensions, wall.defaultBlockState(), original);
                    reused = WallShapes.get(dimensions, wall.defaultBlockState());
                }
                check(reused != null && reused.keySet().equals(original.keySet()), "other states");
                for (BlockState state : original.keySet()) {
                    check(!Shapes.joinIsNotEmpty(original.get(state), reused.get(state), BooleanOp.NOT_SAME), "other shape for " + state);
                    check(original.get(state).toAabbs().equals(reused.get(state).toAabbs()), "other boxes for " + state);
                }
            }
        }
        System.out.println("OK: shapes of " + sizes.size() + " wall sizes identical on " + walls.size() + " walls");
    }

    @SuppressWarnings("unchecked")
    private static Map<BlockState, VoxelShape> invoke(Method method, Block wall, float[] s) throws Exception {
        return (Map<BlockState, VoxelShape>) method.invoke(wall, s[0], s[1], s[2], s[3], s[4], s[5]);
    }
}
