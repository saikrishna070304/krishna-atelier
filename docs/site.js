const comparison = document.querySelector('#compare');
const divider = comparison.querySelector('input');
const result = document.querySelector('#after');
const choices = document.querySelectorAll('.choices button');
function reveal(){
  const percent = Number(divider.value);
  comparison.style.setProperty('--split', percent + '%');
  comparison.querySelector('.start').style.opacity = percent > 26 ? 1 : 0;
  comparison.querySelector('.end').style.opacity = percent < 74 ? 1 : 0;
  divider.setAttribute('aria-valuetext', percent + '% original, ' + (100-percent) + '% try-on');
}
divider.addEventListener('input',reveal);
reveal();
for(const button of choices){
  button.addEventListener('click',()=>{
    for(const option of choices) option.setAttribute('aria-pressed',String(button===option));
    result.alt='Fictional model in the selected ' + button.textContent.toLowerCase();
    result.src='assets/' + button.dataset.id + '.webp';
    if(Number(divider.value)>72)divider.value=43;
    reveal();
  });
}
window.addEventListener('load',()=>{
  for(const button of choices){
    const image=new Image();
    image.src='assets/' +button.dataset.id+ '.webp';
  }
});

