#rm *.exe
#rm *.obj
clear
echo "nasm -f win32 $1.asm"
nasm -f win32 $1.asm
echo "golink /entry:Start /console kernel32.dll user32.dll $1.obj"
golink /entry:Start /console kernel32.dll user32.dll $1.obj
echo "Compilation done!"
