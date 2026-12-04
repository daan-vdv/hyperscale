package dev.daan.hyperscale.item;

import java.util.List;
import java.util.Locale;

import dev.daan.hyperscale.hall.CalibrationProgress;
import dev.daan.hyperscale.hall.FluidStackCount;
import dev.daan.hyperscale.hall.StackCount;
import dev.daan.hyperscale.record.RecordLimits;
import dev.daan.hyperscale.registry.ModDataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;

public class EmptyImageCardItem extends Item {
    public EmptyImageCardItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        CalibrationProgress progress = stack.get(ModDataComponents.CALIBRATION_PROGRESS.get());
        if (progress == null || !progress.hasPattern()) {
            tooltip.add(Component.translatable("tooltip.hyperscale.empty_image"));
            return;
        }

        tooltip.add(Component.translatable(
                "tooltip.hyperscale.empty_image_progress",
                progress.matched(),
                RecordLimits.CYCLES
        ));
        if (progress.tickSum() > 0 && progress.matched() > 0) {
            double avgSeconds = (progress.tickSum() / (double) progress.matched()) / 20.0D;
            tooltip.add(Component.translatable(
                    "tooltip.hyperscale.empty_image_time",
                    String.format(Locale.ROOT, "%.1f", avgSeconds)
            ));
        }
        if (progress.patternEnergy() > 0L) {
            tooltip.add(Component.translatable("tooltip.hyperscale.empty_image_energy", progress.patternEnergy()));
        }
        tooltip.add(Component.translatable("tooltip.hyperscale.image_inputs"));
        this.addStacks(tooltip, progress.inputs());
        this.addFluids(tooltip, progress.fluidInputs());
        tooltip.add(Component.translatable("tooltip.hyperscale.image_outputs"));
        this.addStacks(tooltip, progress.outputs());
        this.addFluids(tooltip, progress.fluidOutputs());
        tooltip.add(Component.translatable("tooltip.hyperscale.empty_image_resume"));
    }

    private void addStacks(List<Component> tooltip, List<StackCount> stacks) {
        int shown = 0;
        for (StackCount stack : stacks) {
            if (shown == 6) {
                tooltip.add(Component.translatable("tooltip.hyperscale.image_more", stacks.size() - shown));
                return;
            }
            Item item = BuiltInRegistries.ITEM.get(stack.item());
            tooltip.add(Component.translatable(
                    "tooltip.hyperscale.image_stack",
                    stack.count(),
                    Component.translatable(item.getDescriptionId())
            ));
            shown++;
        }
    }

    private void addFluids(List<Component> tooltip, List<FluidStackCount> fluids) {
        int shown = 0;
        for (FluidStackCount entry : fluids) {
            if (shown == 6) {
                tooltip.add(Component.translatable("tooltip.hyperscale.image_more", fluids.size() - shown));
                return;
            }
            Fluid fluid = BuiltInRegistries.FLUID.get(entry.fluid());
            Component name = new FluidStack(fluid, entry.amount()).getHoverName();
            tooltip.add(Component.translatable("tooltip.hyperscale.image_fluid", entry.amount(), name));
            shown++;
        }
    }
}
